package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.SalarySheetType
import com.example.data.model.SkillLevel
import com.example.ui.components.CompactFilterDropdown
import com.example.ui.components.FilterDropdownOption
import com.example.ui.components.HrLetterCompletionDialog
import com.example.ui.components.matchesEmployeeQuery
import com.example.util.HrLetterType
import com.example.util.HrLettersPdfGenerator
import com.example.util.SalarySlipPdfGenerator
import kotlinx.coroutines.launch

@Composable
fun HrLettersScreen(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    skillLevels: List<SkillLevel> = emptyList(),
    preselectedEmployeeId: String = "",
    initialType: HrLetterType = HrLetterType.OFFER_LETTER,
    onSaveEmployee: (Employee, (String) -> Unit) -> Unit = { _, cb -> cb("") },
    onAddSiteToFirm: (BusinessProfile, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preEmp = remember(preselectedEmployeeId, employees) { employees.firstOrNull { it.id == preselectedEmployeeId } }

    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var selectedFirmId by remember { mutableStateOf(preEmp?.firmId ?: firms.firstOrNull()?.id ?: DefaultFirms.UTILITY_ID) }
    var selectedSite by remember { mutableStateOf(preEmp?.siteLocation?.ifBlank { DefaultSites.ALL_SITES } ?: DefaultSites.ALL_SITES) }
    var selectedIds by remember(preEmp) { mutableStateOf(if (preEmp != null) setOf(preEmp.id) else emptySet()) }
    var searchQuery by remember { mutableStateOf("") }
    var clientCompany by remember { mutableStateOf("") }
    var validUntil by remember { mutableStateOf("") }
    var dailyRateNote by remember { mutableStateOf("") }
    var customRemarks by remember { mutableStateOf("") }
    var isGenerating by remember { mutableStateOf(false) }
    var isSavingProfile by remember { mutableStateOf(false) }
    var pendingCompletionEmp by remember { mutableStateOf<Employee?>(null) }

    val firm = remember(firms, selectedFirmId) { firms.firstOrNull { it.id == selectedFirmId } }
    val sites = remember(firm, employees) { DefaultSites.sitesForFirm(firm, employees) }
    val candidates = remember(employees, selectedFirmId, selectedSite) {
        employees.filter { emp ->
            emp.firmId == selectedFirmId &&
                (selectedSite == DefaultSites.ALL_SITES || emp.siteLocation.equals(selectedSite, ignoreCase = true))
        }.sortedBy { it.fullName.lowercase() }
    }
    val visibleCandidates = remember(candidates, searchQuery) {
        if (searchQuery.isBlank()) candidates else candidates.filter { matchesEmployeeQuery(it, searchQuery) }
    }
    val selectedWorkers = remember(candidates, selectedIds) {
        candidates.filter { it.id in selectedIds }
    }

    val typeOptions = remember {
        HrLetterType.entries.map { FilterDropdownOption(it, it.label, it.subtitle) }
    }
    val firmOptions = remember(firms) {
        firms.map { FilterDropdownOption(it.id, DefaultFirms.shortLabelFor(it), it.companyName) }
    }
    val siteOptions = remember(sites) {
        listOf(FilterDropdownOption(DefaultSites.ALL_SITES, "All Sites")) +
            sites.map { FilterDropdownOption(it, it) }
    }

    fun runPdfExport(
        workers: List<Employee>,
        type: HrLetterType,
        clientName: String = clientCompany.trim(),
        rateNote: String = dailyRateNote.trim(),
        remarksText: String = customRemarks.trim(),
        rateBasis: SalarySheetType = SalarySheetType.ACTUAL,
        effectiveDateIso: String = "",
        prevSkillName: String = "",
        prevDailyRate: Double = 0.0,
        onDone: () -> Unit = {}
    ) {
        isGenerating = true
        scope.launch {
            val siteName = if (selectedSite == DefaultSites.ALL_SITES) {
                workers.first().siteLocation.ifBlank { "Contract Site" }
            } else selectedSite
            HrLettersPdfGenerator.generateLetterPdf(
                context = context,
                type = type,
                profile = firm,
                employees = workers,
                siteName = siteName,
                clientCompanyName = clientName,
                validUntilIso = validUntil.trim(),
                dailyRateNote = rateNote,
                customRemarks = remarksText,
                rateBasis = rateBasis,
                effectiveDateIso = effectiveDateIso,
                prevSkillName = prevSkillName,
                prevDailyRate = prevDailyRate
            ).onSuccess { file ->
                SalarySlipPdfGenerator.sharePdfFile(context, file, "${type.label} — $siteName", "")
            }.onFailure {
                Toast.makeText(context, it.message ?: "PDF failed", Toast.LENGTH_SHORT).show()
            }
            isGenerating = false
            onDone()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CompactFilterDropdown(
                label = "Letter Type",
                selectedValue = selectedType,
                options = typeOptions,
                onSelect = { t ->
                    selectedType = t
                    if (t != HrLetterType.GATE_PASS_REQUEST && selectedIds.size > 1) {
                        selectedIds = setOfNotNull(selectedIds.firstOrNull())
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                testTag = "hr_letters_type_dropdown"
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CompactFilterDropdown(
                    label = "Firm",
                    selectedValue = selectedFirmId,
                    options = firmOptions,
                    onSelect = {
                        selectedFirmId = it
                        selectedSite = DefaultSites.ALL_SITES
                        selectedIds = emptySet()
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "hr_letters_firm_dropdown"
                )
                CompactFilterDropdown(
                    label = "Site",
                    selectedValue = selectedSite,
                    options = siteOptions,
                    onSelect = { selectedSite = it },
                    isHighlighted = selectedSite != DefaultSites.ALL_SITES,
                    modifier = Modifier.weight(1f),
                    testTag = "hr_letters_site_dropdown"
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = clientCompany,
                    onValueChange = { clientCompany = it },
                    label = { Text("Client Company Name (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("hr_letters_client_input")
                )
                if (selectedType == HrLetterType.GATE_PASS_REQUEST) {
                    OutlinedTextField(
                        value = validUntil,
                        onValueChange = { validUntil = it },
                        label = { Text("Valid Until (YYYY-MM-DD)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("hr_letters_valid_until_input")
                    )
                }
                if (selectedType.isAppointmentFamily) {
                    OutlinedTextField(
                        value = dailyRateNote,
                        onValueChange = { dailyRateNote = it },
                        label = { Text("Custom Wage Note (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("hr_letters_rate_note_input")
                    )
                }
                if (selectedType != HrLetterType.GATE_PASS_REQUEST) {
                    OutlinedTextField(
                        value = customRemarks,
                        onValueChange = { customRemarks = it },
                        label = {
                            Text(
                                if (selectedType.isAppointmentFamily) "Additional Terms (optional)"
                                else "Conduct / Remarks (optional)"
                            )
                        },
                        maxLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("hr_letters_remarks_input")
                    )
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (selectedType == HrLetterType.GATE_PASS_REQUEST) "Select Workers (${selectedWorkers.size})" else "Select Worker",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (selectedType == HrLetterType.GATE_PASS_REQUEST && visibleCandidates.isNotEmpty()) {
                        val allVisibleSelected = visibleCandidates.all { it.id in selectedIds }
                        FilterChip(
                            selected = allVisibleSelected,
                            onClick = {
                                val visibleIds = visibleCandidates.map { it.id }.toSet()
                                selectedIds = if (allVisibleSelected) selectedIds - visibleIds else selectedIds + visibleIds
                            },
                            label = { Text(if (allVisibleSelected) "Clear Visible" else "Select All (${visibleCandidates.size})") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search worker by name, code, site…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("hr_letters_search_input")
                )
            }
        }
        items(visibleCandidates, key = { it.id }) { emp ->
            val checked = emp.id in selectedIds
            val readiness = remember(emp, selectedType, firm) {
                if (selectedType == HrLetterType.GATE_PASS_REQUEST) null
                else HrLettersPdfGenerator.checkReadiness(emp, selectedType, firm)
            }
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clickable {
                    selectedIds = if (selectedType == HrLetterType.GATE_PASS_REQUEST) {
                        if (checked) selectedIds - emp.id else selectedIds + emp.id
                    } else {
                        setOf(emp.id)
                    }
                }
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = checked, onCheckedChange = {
                        selectedIds = if (selectedType == HrLetterType.GATE_PASS_REQUEST) {
                            if (it) selectedIds + emp.id else selectedIds - emp.id
                        } else {
                            if (it) setOf(emp.id) else emptySet()
                        }
                    })
                    Column(Modifier.weight(1f)) {
                        Text(emp.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "${emp.empCode.ifBlank { "No Code" }} • ${HrLettersPdfGenerator.resolveEffectiveDesignation(emp).ifBlank { "No Trade" }} • ${emp.siteLocation.ifBlank { "No Site" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (readiness != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (readiness.isReady) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                        ) {
                            Text(
                                text = if (readiness.isReady) "Ready" else "Missing ${readiness.missingCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (readiness.isReady) MaterialTheme.colorScheme.onTertiaryContainer
                                else MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
        item {
            Button(
                onClick = {
                    if (selectedWorkers.isEmpty() || isGenerating || isSavingProfile) return@Button
                    if (selectedType != HrLetterType.GATE_PASS_REQUEST) {
                        val worker = selectedWorkers.first()
                        val readiness = HrLettersPdfGenerator.checkReadiness(worker, selectedType, firm)
                        if (!readiness.isReady || selectedType == HrLetterType.REAPPOINTMENT || selectedType == HrLetterType.PROMOTION) {
                            pendingCompletionEmp = worker
                            return@Button
                        }
                    }
                    runPdfExport(selectedWorkers, selectedType)
                },
                enabled = selectedWorkers.isNotEmpty() && !isGenerating && !isSavingProfile,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("hr_letter_generate_button")
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(if (isGenerating) "Generating PDF…" else "Generate & Share ${selectedType.label}")
            }
        }
    }

    pendingCompletionEmp?.let { targetEmp ->
        HrLetterCompletionDialog(
            employee = targetEmp,
            firm = firm,
            availableSites = sites,
            letterType = selectedType,
            skillLevels = skillLevels,
            allowModeSwitch = selectedType.isAppointmentFamily,
            initialClientCompany = clientCompany,
            initialNote = customRemarks,
            isBusy = isSavingProfile || isGenerating,
            onDismiss = { if (!isSavingProfile && !isGenerating) pendingCompletionEmp = null },
            onAddNewSite = { newSite -> if (firm != null) onAddSiteToFirm(firm, newSite) },
            onSaveAndGenerateExtended = { res ->
                selectedType = res.letterType
                clientCompany = res.clientCompany
                customRemarks = res.customNote
                isSavingProfile = true
                onSaveEmployee(res.updatedEmployee) { _ ->
                    isSavingProfile = false
                    pendingCompletionEmp = null
                    runPdfExport(
                        workers = listOf(res.updatedEmployee),
                        type = res.letterType,
                        clientName = res.clientCompany,
                        remarksText = res.customNote,
                        rateBasis = res.rateBasis,
                        effectiveDateIso = res.effectiveDateIso,
                        prevSkillName = res.prevSkillName,
                        prevDailyRate = res.prevDailyRate
                    )
                }
            }
        )
    }
}
