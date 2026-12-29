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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultSkillLevels
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import com.example.data.model.SkillLevel
import com.example.ui.theme.JetBrainsMono
import com.example.util.HrLetterField
import com.example.util.HrLetterType
import com.example.util.HrLettersPdfGenerator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class HrLetterDialogResult(
    val updatedEmployee: Employee,
    val letterType: HrLetterType,
    val rateBasis: SalarySheetType,
    val effectiveDateIso: String,
    val clientCompany: String,
    val customNote: String,
    val prevSkillName: String,
    val prevDailyRate: Double,
    val appendedRevisionLog: Boolean
)

/**
 * Unified modal for Offer / Appointment, Re-appointment, Promotion / Salary Hike,
 * and Experience Certificates. Automatically links Firm/Site-scoped Skill Levels to
 * Designation & Actual/Compliance daily wage rates with live delta preview and optional
 * revision logging inside employee notes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HrLetterCompletionDialog(
    employee: Employee,
    firm: BusinessProfile?,
    availableSites: List<String>,
    letterType: HrLetterType,
    skillLevels: List<SkillLevel> = emptyList(),
    initialRateBasis: SalarySheetType = SalarySheetType.ACTUAL,
    allowModeSwitch: Boolean = false,
    initialClientCompany: String = "",
    initialNote: String = "",
    isBusy: Boolean = false,
    onDismiss: () -> Unit,
    onAddNewSite: ((String) -> Unit)? = null,
    onSaveAndGenerate: (updatedEmployee: Employee, clientCompany: String, customNote: String) -> Unit = { _, _, _ -> },
    onSaveAndGenerateExtended: ((HrLetterDialogResult) -> Unit)? = null
) {
    var activeType by remember(employee.id, letterType) { mutableStateOf(letterType) }
    val isAppointmentFamily = activeType.isAppointmentFamily
    val isRevision = activeType == HrLetterType.REAPPOINTMENT || activeType == HrLetterType.PROMOTION

    var rateBasis by remember(employee.id, initialRateBasis) { mutableStateOf(initialRateBasis) }
    var fullName by remember(employee.id) { mutableStateOf(employee.fullName) }
    var empCode by remember(employee.id) { mutableStateOf(employee.empCode) }
    var siteLocation by remember(employee.id) {
        mutableStateOf(DefaultSites.canonicalSiteName(employee.siteLocation))
    }

    val scopedSkills = remember(skillLevels, employee.firmId, siteLocation) {
        skillLevels
            .filter { it.matchesFirmAndSite(employee.firmId, siteLocation) }
            .sortedWith(
                compareByDescending<SkillLevel> { it.scopeRank(employee.firmId, siteLocation) }
                    .thenBy { it.sortOrder }
                    .thenBy { it.name.lowercase(Locale.US) }
            )
    }

    val initialSkill = remember(employee.id, skillLevels) {
        skillLevels.firstOrNull { it.id == employee.skillLevelId && employee.skillLevelId.isNotBlank() }
            ?: if (employee.skillLevelName.isNotBlank()) {
                DefaultSkillLevels.resolveMatch(skillLevels, employee.skillLevelName, employee.firmId, employee.siteLocation)
            } else null
    }

    var selectedSkillId by remember(employee.id) { mutableStateOf(initialSkill?.id.orEmpty()) }
    var designation by remember(employee.id) {
        mutableStateOf(HrLettersPdfGenerator.resolveEffectiveDesignation(employee))
    }
    var dateOfJoining by remember(employee.id) { mutableStateOf(employee.dateOfJoining) }
    var effectiveDate by remember(employee.id) { mutableStateOf(PayrollFormatters.todayIso()) }
    var dateOfExit by remember(employee.id) { mutableStateOf(employee.dateOfExit) }
    var mobileNumber by remember(employee.id) { mutableStateOf(employee.mobileNumber) }

    val prevSkillLabel = remember(employee.id) {
        employee.skillLevelName.ifBlank { employee.designation }
    }
    val prevRateForBasis = remember(employee.id, rateBasis) {
        when (rateBasis) {
            SalarySheetType.ACTUAL -> employee.actualDailyRate.takeIf { it > 0.0 } ?: employee.complianceDailyRate
            SalarySheetType.COMPLIANCE -> employee.complianceDailyRate.takeIf { it > 0.0 } ?: employee.actualDailyRate
        }
    }

    var dailyRateText by remember(employee.id) {
        val current = when (initialRateBasis) {
            SalarySheetType.ACTUAL -> employee.actualDailyRate.takeIf { it > 0.0 } ?: employee.complianceDailyRate
            SalarySheetType.COMPLIANCE -> employee.complianceDailyRate.takeIf { it > 0.0 } ?: employee.actualDailyRate
        }
        mutableStateOf(if (current > 0.0) PayrollFormatters.formatNumber(current) else "")
    }
    var clientCompany by remember(employee.id, initialClientCompany) { mutableStateOf(initialClientCompany) }
    var customNote by remember(employee.id, initialNote) { mutableStateOf(initialNote) }
    var appendRevisionLog by remember(employee.id, activeType) { mutableStateOf(isRevision) }
    var showErrors by remember { mutableStateOf(false) }

    var showDojPicker by remember { mutableStateOf(false) }
    var showEffectivePicker by remember { mutableStateOf(false) }
    var showExitPicker by remember { mutableStateOf(false) }

    val selectedSkill = remember(selectedSkillId, skillLevels) {
        skillLevels.firstOrNull { it.id == selectedSkillId }
    }
    val draftRate = dailyRateText.trim().toDoubleOrNull() ?: 0.0

    val draftEmployee = employee.copy(
        fullName = fullName.trim(),
        empCode = empCode.trim(),
        skillLevelId = selectedSkill?.id ?: employee.skillLevelId,
        skillLevelName = selectedSkill?.name ?: employee.skillLevelName,
        designation = designation.trim().ifBlank { selectedSkill?.name.orEmpty() },
        siteLocation = DefaultSites.canonicalSiteName(siteLocation),
        dateOfJoining = dateOfJoining.trim(),
        dateOfExit = dateOfExit.trim(),
        mobileNumber = mobileNumber.trim(),
        actualDailyRate = if (isAppointmentFamily && rateBasis == SalarySheetType.ACTUAL && draftRate > 0.0) {
            draftRate
        } else if (isAppointmentFamily && selectedSkill != null && selectedSkill.actualDailyRate > 0.0 && isRevision) {
            selectedSkill.actualDailyRate
        } else employee.actualDailyRate,
        actualOtHourlyRate = if (isAppointmentFamily && selectedSkill != null && selectedSkill.actualOtHourlyRate > 0.0 && selectedSkill.id != employee.skillLevelId) {
            selectedSkill.actualOtHourlyRate
        } else employee.actualOtHourlyRate,
        complianceDailyRate = if (isAppointmentFamily && rateBasis == SalarySheetType.COMPLIANCE && draftRate > 0.0) {
            draftRate
        } else if (isAppointmentFamily && selectedSkill != null && selectedSkill.complianceDailyRate > 0.0 && isRevision) {
            selectedSkill.complianceDailyRate
        } else employee.complianceDailyRate,
        complianceOtHourlyRate = if (isAppointmentFamily && selectedSkill != null && selectedSkill.complianceOtHourlyRate > 0.0 && selectedSkill.id != employee.skillLevelId) {
            selectedSkill.complianceOtHourlyRate
        } else employee.complianceOtHourlyRate
    )

    val initialMissing = remember(employee.id, activeType) {
        HrLettersPdfGenerator.checkReadiness(employee, activeType, firm).missingFields.toSet()
    }
    val currentMissing = HrLettersPdfGenerator.checkReadiness(draftEmployee, activeType, firm).missingFields
    val isFieldHighlighted = { field: HrLetterField ->
        (field in initialMissing || showErrors) && field in currentMissing
    }
    val rateDelta = remember(prevRateForBasis, draftRate) {
        HrLettersPdfGenerator.computeRateDelta(prevRateForBasis, draftRate)
    }
    val showDeltaBanner = isAppointmentFamily && (isRevision || selectedSkillId != initialSkill?.id.orEmpty() || (prevRateForBasis > 0 && draftRate > 0 && kotlin.math.abs(draftRate - prevRateForBasis) > 0.01))

    val skillOptions = remember(scopedSkills, initialSkill) {
        val list = buildList {
            add(FilterDropdownOption("", "— Keep Custom / No Skill —", "Manual designation & rate"))
            val merged = (listOfNotNull(initialSkill) + scopedSkills).distinctBy { it.id }
            merged.forEach { sk ->
                add(
                    FilterDropdownOption(
                        value = sk.id,
                        label = sk.name,
                        subtitle = "Actual ₹${PayrollFormatters.formatNumber(sk.actualDailyRate)}/d • Comp ₹${PayrollFormatters.formatNumber(sk.complianceDailyRate)}/d"
                    )
                )
            }
        }
        list
    }

    val modeOptions = remember {
        listOf(
            FilterDropdownOption(HrLetterType.OFFER_LETTER, "Offer / Appointment", "New joining terms"),
            FilterDropdownOption(HrLetterType.REAPPOINTMENT, "Re-appointment", "Renewed role / site"),
            FilterDropdownOption(HrLetterType.PROMOTION, "Promotion / Hike", "Skill upgrade & wage revision")
        )
    }

    val dialogTitle = when (activeType) {
        HrLetterType.PROMOTION -> "Promote / Revise Salary"
        HrLetterType.REAPPOINTMENT -> "Re-appointment Letter"
        HrLetterType.OFFER_LETTER -> "Appointment Letter"
        else -> "Complete Experience Certificate"
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = {
            Icon(
                imageVector = when {
                    activeType == HrLetterType.PROMOTION -> Icons.Rounded.TrendingUp
                    currentMissing.isNotEmpty() -> Icons.Rounded.WarningAmber
                    else -> Icons.Rounded.Description
                },
                contentDescription = null,
                tint = if (currentMissing.isNotEmpty()) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(text = dialogTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (currentMissing.isNotEmpty()) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (currentMissing.isNotEmpty()) MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                        else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                    )
                ) {
                    Text(
                        text = if (currentMissing.isNotEmpty()) {
                            "Missing: ${currentMissing.joinToString(", ") { it.label }}. Pick a Skill Level below to auto-fill Designation & Wage Rate."
                        } else {
                            "Ready for ${employee.fullName.ifBlank { "this employee" }}. Saving updates profile & generates PDF immediately."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if ((allowModeSwitch || isRevision) && isAppointmentFamily) {
                    CompactFilterDropdown(
                        label = "Letter Type",
                        selectedValue = activeType,
                        options = modeOptions,
                        onSelect = { nextType ->
                            activeType = nextType
                            appendRevisionLog = nextType == HrLetterType.REAPPOINTMENT || nextType == HrLetterType.PROMOTION
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "hr_completion_type_dropdown"
                    )
                }

                if (isAppointmentFamily && skillLevels.isNotEmpty()) {
                    CompactFilterDropdown(
                        label = "Skill Level (auto-fills Designation & Rate)",
                        selectedValue = selectedSkillId,
                        options = skillOptions,
                        onSelect = { newId ->
                            selectedSkillId = newId
                            val sk = skillLevels.firstOrNull { it.id == newId }
                            if (sk != null) {
                                designation = sk.name
                                val newRate = sk.dailyRateFor(rateBasis).takeIf { it > 0.0 }
                                    ?: sk.dailyRateFor(if (rateBasis == SalarySheetType.ACTUAL) SalarySheetType.COMPLIANCE else SalarySheetType.ACTUAL)
                                if (newRate > 0.0) {
                                    dailyRateText = PayrollFormatters.formatNumber(newRate)
                                }
                            }
                        },
                        isHighlighted = selectedSkillId.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "hr_completion_skill_dropdown"
                    )
                }

                if (isAppointmentFamily) {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier.fillMaxWidth().testTag("hr_completion_rate_basis_toggle")
                    ) {
                        val options = listOf(SalarySheetType.ACTUAL to "Actual Rate", SalarySheetType.COMPLIANCE to "Compliance Rate")
                        options.forEachIndexed { idx, (basis, label) ->
                            SegmentedButton(
                                selected = rateBasis == basis,
                                onClick = {
                                    rateBasis = basis
                                    val fromSkill = selectedSkill?.dailyRateFor(basis) ?: 0.0
                                    val fromEmp = when (basis) {
                                        SalarySheetType.ACTUAL -> employee.actualDailyRate
                                        SalarySheetType.COMPLIANCE -> employee.complianceDailyRate
                                    }
                                    val next = fromSkill.takeIf { it > 0.0 } ?: fromEmp
                                    if (next > 0.0) {
                                        dailyRateText = PayrollFormatters.formatNumber(next)
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(idx, options.size),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                if (showDeltaBanner) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Skill / Rate Revision Summary",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${prevSkillLabel.ifBlank { "—" }} (${if (prevRateForBasis > 0) "${PayrollFormatters.formatInr(prevRateForBasis)}/d" else "—"})  →  ${selectedSkill?.name ?: designation.ifBlank { "—" }} (${if (draftRate > 0) "${PayrollFormatters.formatInr(draftRate)}/d" else "—"})",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = rateDelta.formatted,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (HrLetterField.FULL_NAME in initialMissing || (showErrors && HrLetterField.FULL_NAME in currentMissing)) {
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Full Name *") },
                        singleLine = true,
                        isError = isFieldHighlighted(HrLetterField.FULL_NAME),
                        supportingText = if (isFieldHighlighted(HrLetterField.FULL_NAME)) {
                            { Text("Required for letterhead address") }
                        } else null,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("hr_completion_name_input")
                    )
                }

                if (HrLetterField.EMP_CODE in initialMissing || (showErrors && HrLetterField.EMP_CODE in currentMissing)) {
                    OutlinedTextField(
                        value = empCode,
                        onValueChange = { empCode = it },
                        label = { Text("Employee Code *") },
                        singleLine = true,
                        isError = isFieldHighlighted(HrLetterField.EMP_CODE),
                        supportingText = if (isFieldHighlighted(HrLetterField.EMP_CODE)) {
                            { Text("Required for official reference number") }
                        } else null,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("hr_completion_code_input")
                    )
                }

                OutlinedTextField(
                    value = designation,
                    onValueChange = { designation = it },
                    label = { Text("Designation / Trade *") },
                    placeholder = { Text("Auto-filled from Skill Level or edit") },
                    singleLine = true,
                    isError = isFieldHighlighted(HrLetterField.DESIGNATION),
                    supportingText = if (isFieldHighlighted(HrLetterField.DESIGNATION)) {
                        { Text("Pick a Skill Level or enter trade") }
                    } else null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("hr_completion_designation_input")
                )

                SiteDropdownField(
                    label = "Contract Site *",
                    selectedSite = siteLocation,
                    availableSites = availableSites,
                    onSiteSelected = { siteLocation = it },
                    allowAddNew = true,
                    onAddNewSite = onAddNewSite,
                    supportingText = if (isFieldHighlighted(HrLetterField.SITE)) "Required for deployment location" else null,
                    testTag = "hr_completion_site_dropdown"
                )

                OutlinedTextField(
                    value = mobileNumber,
                    onValueChange = { mobileNumber = it.filter { ch -> ch.isDigit() || ch == '+' || ch == ' ' }.take(14) },
                    label = { Text("Mobile Number *") },
                    placeholder = { Text("10-digit mobile number") },
                    singleLine = true,
                    isError = isFieldHighlighted(HrLetterField.MOBILE),
                    supportingText = if (isFieldHighlighted(HrLetterField.MOBILE)) {
                        { Text("Enter at least 10 digits") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("hr_completion_mobile_input")
                )

                if (isAppointmentFamily) {
                    OutlinedTextField(
                        value = dailyRateText,
                        onValueChange = { input ->
                            dailyRateText = input.filter { it.isDigit() || it == '.' }
                        },
                        label = { Text("Daily Wage Rate (₹/day — ${if (rateBasis == SalarySheetType.COMPLIANCE) "Compliance" else "Actual"}) *") },
                        placeholder = { Text("e.g. 650") },
                        singleLine = true,
                        isError = isFieldHighlighted(HrLetterField.DAILY_RATE),
                        supportingText = if (isFieldHighlighted(HrLetterField.DAILY_RATE)) {
                            { Text("Enter agreed daily wage rate (> 0)") }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("hr_completion_rate_input")
                    )
                }

                OutlinedTextField(
                    value = dateOfJoining,
                    onValueChange = { dateOfJoining = it },
                    label = { Text("Date of Joining (YYYY-MM-DD) *") },
                    placeholder = { Text(PayrollFormatters.todayIso()) },
                    singleLine = true,
                    isError = isFieldHighlighted(HrLetterField.DATE_OF_JOINING),
                    trailingIcon = {
                        IconButton(onClick = { showDojPicker = true }) {
                            Icon(Icons.Rounded.CalendarToday, contentDescription = "Pick date of joining", modifier = Modifier.size(18.dp))
                        }
                    },
                    supportingText = if (isFieldHighlighted(HrLetterField.DATE_OF_JOINING)) {
                        { Text("Pick or enter joining date") }
                    } else null,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("hr_completion_doj_input")
                )

                if (isRevision) {
                    OutlinedTextField(
                        value = effectiveDate,
                        onValueChange = { effectiveDate = it },
                        label = { Text("Effective Date of Revision (YYYY-MM-DD)") },
                        placeholder = { Text(PayrollFormatters.todayIso()) },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = { showEffectivePicker = true }) {
                                Icon(Icons.Rounded.CalendarToday, contentDescription = "Pick effective date", modifier = Modifier.size(18.dp))
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("hr_completion_effective_input")
                    )
                }

                if (!isAppointmentFamily) {
                    OutlinedTextField(
                        value = dateOfExit,
                        onValueChange = { dateOfExit = it },
                        label = { Text("Date of Exit / Relieving (YYYY-MM-DD) *") },
                        placeholder = { Text(PayrollFormatters.todayIso()) },
                        singleLine = true,
                        isError = isFieldHighlighted(HrLetterField.DATE_OF_EXIT),
                        trailingIcon = {
                            IconButton(onClick = { showExitPicker = true }) {
                                Icon(Icons.Rounded.CalendarToday, contentDescription = "Pick date of exit", modifier = Modifier.size(18.dp))
                            }
                        },
                        supportingText = if (isFieldHighlighted(HrLetterField.DATE_OF_EXIT)) {
                            { Text("Pick or enter relieving date") }
                        } else null,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("hr_completion_exit_input")
                    )
                }

                OutlinedTextField(
                    value = clientCompany,
                    onValueChange = { clientCompany = it },
                    label = { Text("Client Company Name (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("hr_completion_client_input")
                )

                OutlinedTextField(
                    value = customNote,
                    onValueChange = { customNote = it },
                    label = {
                        Text(if (isAppointmentFamily) "Additional Terms (optional)" else "Conduct / Remarks (optional)")
                    },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("hr_completion_note_input")
                )

                if (isAppointmentFamily) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { appendRevisionLog = !appendRevisionLog }
                            .testTag("hr_completion_revision_log_row")
                    ) {
                        Checkbox(
                            checked = appendRevisionLog,
                            onCheckedChange = { appendRevisionLog = it }
                        )
                        Text(
                            text = "Record dated skill/rate revision in worker notes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (currentMissing.isNotEmpty()) {
                        showErrors = true
                        return@Button
                    }
                    val effIso = effectiveDate.trim().ifBlank { PayrollFormatters.todayIso() }
                    val refNo = HrLettersPdfGenerator.buildRefNumber(activeType, firm, draftEmployee)
                    val finalEmployee = if (appendRevisionLog && isAppointmentFamily) {
                        val line = HrLettersPdfGenerator.formatRevisionLogEntry(
                            type = activeType,
                            effectiveDateIso = effIso,
                            oldSkill = prevSkillLabel,
                            newSkill = selectedSkill?.name ?: draftEmployee.designation,
                            oldRate = prevRateForBasis,
                            newRate = draftRate,
                            rateBasis = rateBasis,
                            refNo = refNo
                        )
                        val mergedNotes = listOf(draftEmployee.notes.trim(), line)
                            .filter { it.isNotBlank() }
                            .joinToString("\n")
                        draftEmployee.copy(notes = mergedNotes)
                    } else {
                        draftEmployee
                    }
                    if (onSaveAndGenerateExtended != null) {
                        onSaveAndGenerateExtended(
                            HrLetterDialogResult(
                                updatedEmployee = finalEmployee,
                                letterType = activeType,
                                rateBasis = rateBasis,
                                effectiveDateIso = effIso,
                                clientCompany = clientCompany.trim(),
                                customNote = customNote.trim(),
                                prevSkillName = prevSkillLabel,
                                prevDailyRate = prevRateForBasis,
                                appendedRevisionLog = appendRevisionLog && isAppointmentFamily
                            )
                        )
                    } else {
                        onSaveAndGenerate(finalEmployee, clientCompany.trim(), customNote.trim())
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.heightIn(min = 48.dp).testTag("hr_completion_save_generate_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (isBusy) "Saving…" else "Save & Generate")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
                modifier = Modifier.heightIn(min = 48.dp).testTag("hr_completion_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )

    if (showDojPicker) {
        IsoDatePickerDialog(
            onDismiss = { showDojPicker = false },
            onPicked = { iso -> dateOfJoining = iso; showDojPicker = false }
        )
    }
    if (showEffectivePicker) {
        IsoDatePickerDialog(
            onDismiss = { showEffectivePicker = false },
            onPicked = { iso -> effectiveDate = iso; showEffectivePicker = false }
        )
    }
    if (showExitPicker) {
        IsoDatePickerDialog(
            onDismiss = { showExitPicker = false },
            onPicked = { iso -> dateOfExit = iso; showExitPicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IsoDatePickerDialog(
    onDismiss: () -> Unit,
    onPicked: (String) -> Unit
) {
    val state = rememberDatePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis
                if (millis != null) {
                    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                    onPicked(sdf.format(Date(millis)))
                } else {
                    onDismiss()
                }
            }) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    ) {
        DatePicker(state = state)
    }
}
