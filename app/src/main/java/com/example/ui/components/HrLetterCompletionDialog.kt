package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.util.HrLetterField
import com.example.util.HrLetterType
import com.example.util.HrLettersPdfGenerator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Reusable modal shown when generating an Offer/Appointment Letter or Experience Certificate
 * and one or more essential employee profile fields are missing.
 * Pre-populates existing data, highlights missing fields, saves updates back to the worker
 * profile, and triggers immediate PDF generation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HrLetterCompletionDialog(
    employee: Employee,
    firm: BusinessProfile?,
    availableSites: List<String>,
    letterType: HrLetterType,
    initialClientCompany: String = "",
    initialNote: String = "",
    isBusy: Boolean = false,
    onDismiss: () -> Unit,
    onAddNewSite: ((String) -> Unit)? = null,
    onSaveAndGenerate: (updatedEmployee: Employee, clientCompany: String, customNote: String) -> Unit
) {
    val isOffer = letterType == HrLetterType.OFFER_LETTER
    var fullName by remember(employee.id) { mutableStateOf(employee.fullName) }
    var empCode by remember(employee.id) { mutableStateOf(employee.empCode) }
    var designation by remember(employee.id) { mutableStateOf(employee.designation) }
    var siteLocation by remember(employee.id) {
        mutableStateOf(DefaultSites.canonicalSiteName(employee.siteLocation))
    }
    var dateOfJoining by remember(employee.id) { mutableStateOf(employee.dateOfJoining) }
    var dateOfExit by remember(employee.id) { mutableStateOf(employee.dateOfExit) }
    var mobileNumber by remember(employee.id) { mutableStateOf(employee.mobileNumber) }
    var dailyRateText by remember(employee.id) {
        val current = employee.actualDailyRate.takeIf { it > 0.0 } ?: employee.complianceDailyRate
        mutableStateOf(if (current > 0.0) PayrollFormatters.formatNumber(current) else "")
    }
    var clientCompany by remember(employee.id, initialClientCompany) { mutableStateOf(initialClientCompany) }
    var customNote by remember(employee.id, initialNote) { mutableStateOf(initialNote) }
    var showErrors by remember { mutableStateOf(false) }

    var showDojPicker by remember { mutableStateOf(false) }
    var showExitPicker by remember { mutableStateOf(false) }

    val draftRate = dailyRateText.trim().toDoubleOrNull() ?: 0.0
    val draftEmployee = employee.copy(
        fullName = fullName.trim(),
        empCode = empCode.trim(),
        designation = designation.trim(),
        siteLocation = DefaultSites.canonicalSiteName(siteLocation),
        dateOfJoining = dateOfJoining.trim(),
        dateOfExit = dateOfExit.trim(),
        mobileNumber = mobileNumber.trim(),
        actualDailyRate = if (isOffer) {
            if (draftRate > 0.0) draftRate else employee.actualDailyRate
        } else employee.actualDailyRate
    )
    val initialMissing = remember(employee.id, letterType) {
        HrLettersPdfGenerator.checkReadiness(employee, letterType, firm).missingFields.toSet()
    }
    val currentMissing = HrLettersPdfGenerator.checkReadiness(draftEmployee, letterType, firm).missingFields

    val isFieldHighlighted = { field: HrLetterField ->
        (field in initialMissing || showErrors) && field in currentMissing
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = {
            Icon(
                imageVector = if (currentMissing.isNotEmpty()) Icons.Rounded.WarningAmber else Icons.Rounded.Description,
                contentDescription = null,
                tint = if (currentMissing.isNotEmpty()) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (isOffer) "Complete Appointment Letter" else "Complete Experience Certificate",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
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
                            "Missing details needed before generating: ${currentMissing.joinToString(", ") { it.label }}. Saving will update ${employee.fullName.ifBlank { "this employee" }}'s profile."
                        } else {
                            "All essential details are ready. Tap Save & Generate to finalize the official PDF."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (HrLetterField.FULL_NAME in initialMissing || showErrors && HrLetterField.FULL_NAME in currentMissing) {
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

                if (HrLetterField.EMP_CODE in initialMissing || showErrors && HrLetterField.EMP_CODE in currentMissing) {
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
                    placeholder = { Text("e.g. Welder, Fitter, Helper") },
                    singleLine = true,
                    isError = isFieldHighlighted(HrLetterField.DESIGNATION),
                    supportingText = if (isFieldHighlighted(HrLetterField.DESIGNATION)) {
                        { Text("Please enter worker trade or role") }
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

                if (isOffer) {
                    OutlinedTextField(
                        value = dailyRateText,
                        onValueChange = { input ->
                            dailyRateText = input.filter { it.isDigit() || it == '.' }
                        },
                        label = { Text("Daily Wage Rate (₹/day) *") },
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

                if (!isOffer) {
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
                        Text(if (isOffer) "Additional Appointment Terms (optional)" else "Conduct / Remarks (optional)")
                    },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("hr_completion_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (currentMissing.isNotEmpty()) {
                        showErrors = true
                    } else {
                        onSaveAndGenerate(draftEmployee, clientCompany.trim(), customNote.trim())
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
