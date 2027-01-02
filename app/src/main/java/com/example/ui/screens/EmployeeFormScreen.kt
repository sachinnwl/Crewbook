package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.Candidate
import com.example.data.model.ComplianceWageBreakup
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSkillLevels
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.EmployeeDoc
import com.example.data.model.EmployeeDocType
import com.example.data.model.EmploymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.SkillLevel
import com.example.ui.components.CompactFilterDropdown
import com.example.ui.components.ComplianceBreakupDraft
import com.example.ui.components.ComplianceBreakupEditorSection
import com.example.ui.components.ComplianceRateMismatchConfirmDialog
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmployeeAvatar
import com.example.ui.components.FilterDropdownOption
import com.example.ui.components.KycOcrReviewDialog
import com.example.ui.components.SiteDropdownField
import com.example.util.KycOcrEngine
import com.example.util.KycOcrResult
import com.example.util.ParsedEcrEntry
import com.example.util.PhotoUtils
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmployeeFormScreen(
    firms: List<BusinessProfile>,
    defaultFirmId: String,
    existingEmployee: Employee?,
    existingEmployees: List<Employee> = emptyList(),
    existingDocs: List<EmployeeDoc> = emptyList(),
    prefillCandidate: Candidate? = null,
    skillLevels: List<SkillLevel> = emptyList(),
    initialComplianceBreakup: ComplianceWageBreakup? = null,
    customComponents: List<com.example.data.model.CustomWageComponent> = emptyList(),
    suggestedEmpCode: String,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSave: (Employee) -> Unit,
    onSaveWithDocs: ((Employee, Map<EmployeeDocType, String>, Set<EmployeeDocType>) -> Unit)? = null,
    onSaveBreakup: ((ComplianceWageBreakup) -> Unit)? = null,
    onAddSiteToFirm: ((BusinessProfile, String) -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onImportCsv: ((
        targetFirm: BusinessProfile,
        targetSiteLocation: String,
        entries: List<ParsedEcrEntry>,
        updateDuplicates: Boolean,
        importGrossWagesAsBase: Boolean
    ) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEdit = existingEmployee != null
    var addMode by remember { mutableStateOf(0) } // 0 = Single, 1 = Bulk CSV

    var selectedFirmId by remember(existingEmployee, prefillCandidate, defaultFirmId, firms) {
        mutableStateOf(
            existingEmployee?.firmId?.takeIf { it.isNotBlank() }
                ?: prefillCandidate?.firmId?.takeIf { it.isNotBlank() }
                ?: firms.firstOrNull { it.id == defaultFirmId }?.id
                ?: firms.firstOrNull()?.id
                ?: DefaultFirms.UTILITY_ID
        )
    }
    val selectedFirm = firms.firstOrNull { it.id == selectedFirmId } ?: DefaultFirms.list.first()
    val computedNextCode = remember(existingEmployees, selectedFirm.id, selectedFirm.shortCode, selectedFirm.companyName, suggestedEmpCode) {
        if (existingEmployees.isNotEmpty()) {
            PayrollFormatters.generateNextEmpCodeForFirm(
                allEmployees = existingEmployees,
                firmId = selectedFirm.id,
                firmShortCode = selectedFirm.shortCode,
                firmName = selectedFirm.companyName
            )
        } else {
            suggestedEmpCode
        }
    }
    var empCodeManuallyEdited by remember(existingEmployee?.id) { mutableStateOf(isEdit) }
    var fullName by remember(existingEmployee, prefillCandidate) {
        mutableStateOf(existingEmployee?.fullName ?: prefillCandidate?.fullName.orEmpty())
    }
    var empCode by remember(existingEmployee) {
        mutableStateOf(existingEmployee?.empCode?.ifBlank { computedNextCode } ?: computedNextCode)
    }
    var designation by remember(existingEmployee, prefillCandidate) {
        mutableStateOf(existingEmployee?.designation ?: prefillCandidate?.skillTrade.orEmpty())
    }
    var department by remember(existingEmployee) { mutableStateOf(existingEmployee?.department.orEmpty()) }
    var siteLocation by remember(existingEmployee, prefillCandidate) {
        mutableStateOf(DefaultSites.canonicalSiteName(existingEmployee?.siteLocation ?: prefillCandidate?.preferredSite.orEmpty()))
    }
    val firmSites = remember(selectedFirm, existingEmployees) {
        DefaultSites.sitesForFirm(selectedFirm, existingEmployees)
    }
    var status by remember(existingEmployee) { mutableStateOf(existingEmployee?.statusEnum ?: EmploymentStatus.ACTIVE) }
    var dateOfJoining by remember(existingEmployee) { mutableStateOf(PayrollFormatters.normalizeDateToIso(existingEmployee?.dateOfJoining.orEmpty())) }
    var dateOfBirth by remember(existingEmployee) { mutableStateOf(PayrollFormatters.normalizeDateToIso(existingEmployee?.dateOfBirth.orEmpty())) }
    var gender by remember(existingEmployee) { mutableStateOf(existingEmployee?.gender.orEmpty()) }
    var fatherOrSpouseName by remember(existingEmployee) { mutableStateOf(existingEmployee?.fatherOrSpouseName.orEmpty()) }
    var bloodGroup by remember(existingEmployee) { mutableStateOf(existingEmployee?.bloodGroup.orEmpty()) }
    var mobileNumber by remember(existingEmployee, prefillCandidate) {
        mutableStateOf(existingEmployee?.mobileNumber ?: prefillCandidate?.mobileNumber.orEmpty())
    }
    var emergencyContact by remember(existingEmployee) { mutableStateOf(existingEmployee?.emergencyContact.orEmpty()) }
    var aadhaarNumber by remember(existingEmployee) { mutableStateOf(existingEmployee?.aadhaarNumber.orEmpty()) }
    var panNumber by remember(existingEmployee) { mutableStateOf(existingEmployee?.panNumber.orEmpty()) }
    var uanNumber by remember(existingEmployee) { mutableStateOf(existingEmployee?.uanNumber.orEmpty()) }
    var esiNumber by remember(existingEmployee) { mutableStateOf(existingEmployee?.esiNumber.orEmpty()) }
    var bankName by remember(existingEmployee) { mutableStateOf(existingEmployee?.bankName.orEmpty()) }
    var bankAccountNumber by remember(existingEmployee) { mutableStateOf(existingEmployee?.bankAccountNumber.orEmpty()) }
    var ifscCode by remember(existingEmployee) { mutableStateOf(existingEmployee?.ifscCode.orEmpty()) }
    var address by remember(existingEmployee) { mutableStateOf(existingEmployee?.address.orEmpty()) }
    var baseSalary by remember(existingEmployee) {
        mutableStateOf(existingEmployee?.baseMonthlySalary?.takeIf { it > 0 }?.toLong()?.toString().orEmpty())
    }
    var hraAmount by remember(existingEmployee) {
        mutableStateOf(existingEmployee?.hraAmount?.takeIf { it > 0 }?.toLong()?.toString().orEmpty())
    }
    var otherAllowance by remember(existingEmployee) {
        mutableStateOf(existingEmployee?.otherAllowance?.takeIf { it > 0 }?.toLong()?.toString().orEmpty())
    }
    val prefillMatchedSkill = remember(existingEmployee, prefillCandidate, skillLevels) {
        if (existingEmployee != null || prefillCandidate == null) null
        else DefaultSkillLevels.resolveMatch(
            skillLevels,
            prefillCandidate.skillTrade,
            prefillCandidate.firmId,
            prefillCandidate.preferredSite
        )
    }
    var actualDailyRate by remember(existingEmployee, prefillCandidate, prefillMatchedSkill) {
        mutableStateOf(
            (existingEmployee?.actualDailyRate
                ?: prefillCandidate?.expectedDailyRate?.takeIf { it > 0.0 }
                ?: prefillMatchedSkill?.actualDailyRate)
                ?.takeIf { it > 0 }
                ?.let { PayrollFormatters.formatNumber(it) }
                .orEmpty()
        )
    }
    var actualOtHourlyRate by remember(existingEmployee, prefillMatchedSkill) {
        mutableStateOf(
            (existingEmployee?.actualOtHourlyRate ?: prefillMatchedSkill?.actualOtHourlyRate)
                ?.takeIf { it > 0 }
                ?.let { PayrollFormatters.formatNumber(it) }
                .orEmpty()
        )
    }
    var complianceDailyRate by remember(existingEmployee, prefillMatchedSkill) {
        mutableStateOf(
            (existingEmployee?.complianceDailyRate ?: prefillMatchedSkill?.complianceDailyRate)
                ?.takeIf { it > 0 }
                ?.let { PayrollFormatters.formatNumber(it) }
                .orEmpty()
        )
    }
    var complianceOtHourlyRate by remember(existingEmployee, prefillMatchedSkill) {
        mutableStateOf(
            (existingEmployee?.complianceOtHourlyRate ?: prefillMatchedSkill?.complianceOtHourlyRate)
                ?.takeIf { it > 0 }
                ?.let { PayrollFormatters.formatNumber(it) }
                .orEmpty()
        )
    }
    var selectedSkillLevelId by remember(existingEmployee, prefillMatchedSkill) {
        mutableStateOf(existingEmployee?.skillLevelId ?: prefillMatchedSkill?.id.orEmpty())
    }
    var selectedSkillLevelName by remember(existingEmployee, prefillMatchedSkill) {
        mutableStateOf(existingEmployee?.skillLevelName ?: prefillMatchedSkill?.name.orEmpty())
    }
    var breakupDraft by remember(existingEmployee?.id, initialComplianceBreakup) {
        mutableStateOf(
            ComplianceBreakupDraft.fromBreakup(
                initialComplianceBreakup?.takeIf { it.isConfigured } ?: ComplianceWageBreakup()
            )
        )
    }
    var showCompMismatchDialog by remember { mutableStateOf(false) }
    var pendingSaveEmployee by remember { mutableStateOf<Employee?>(null) }
    var pfApplicable by remember(existingEmployee) { mutableStateOf(existingEmployee?.pfApplicable ?: true) }
    var esicApplicable by remember(existingEmployee) { mutableStateOf(existingEmployee?.esicApplicable ?: true) }
    var ptrcApplicable by remember(existingEmployee) { mutableStateOf(existingEmployee?.ptrcApplicable ?: true) }
    var mlwfApplicable by remember(existingEmployee) { mutableStateOf(existingEmployee?.mlwfApplicable ?: true) }
    var photoBase64 by remember(existingEmployee) { mutableStateOf(existingEmployee?.photoBase64.orEmpty()) }
    var notes by remember(existingEmployee, prefillCandidate) {
        mutableStateOf(existingEmployee?.notes ?: prefillCandidate?.note.orEmpty())
    }

    var validationError by remember { mutableStateOf<String?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    // Pending KYC document uploads during registration / edit
    var pendingDocUploads by remember(existingEmployee?.id) { mutableStateOf<Map<EmployeeDocType, String>>(emptyMap()) }
    var deletedDocTypes by remember(existingEmployee?.id) { mutableStateOf<Set<EmployeeDocType>>(emptySet()) }
    var activeDocSlot by remember { mutableStateOf<EmployeeDocType?>(null) }
    var scanningDocType by remember { mutableStateOf<EmployeeDocType?>(null) }
    var pendingOcrResult by remember { mutableStateOf<KycOcrResult?>(null) }

    val existingDocsMap = remember(existingDocs) {
        existingDocs.associateBy { it.docTypeEnum }
    }

    fun startLocalOcr(docType: EmployeeDocType, base64: String) {
        if (scanningDocType != null || base64.isBlank()) return
        scanningDocType = docType
        scope.launch {
            val res = KycOcrEngine.scanBase64(docType, base64)
            scanningDocType = null
            res.onSuccess { ocr ->
                pendingOcrResult = ocr
            }.onFailure { err ->
                validationError = err.message ?: "Could not scan ${docType.label}"
            }
        }
    }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = PhotoUtils.encodeUriToThumbnailBase64(context, uri)
                res.onSuccess { encoded ->
                    photoBase64 = encoded
                }.onFailure { err ->
                    validationError = err.message ?: "Could not load selected photo"
                }
            }
        }
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val slot = activeDocSlot ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val res = PhotoUtils.encodeUriToDocumentBase64(context, uri)
                res.onSuccess { encoded ->
                    pendingDocUploads = pendingDocUploads + (slot to encoded)
                    deletedDocTypes = deletedDocTypes - slot
                    startLocalOcr(slot, encoded)
                }.onFailure { err ->
                    validationError = err.message ?: "Could not attach ${slot.label}"
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (isEdit) "Edit Employee" else "Add Employee",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("form_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (isEdit && onDelete != null) {
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier.testTag("form_delete_button")
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete employee",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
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
        ) {
            if (!isEdit && prefillCandidate == null && onImportCsv != null) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    SegmentedButton(
                        selected = addMode == 0,
                        onClick = { addMode = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("add_mode_single_tab")
                    ) {
                        Text("Single")
                    }
                    SegmentedButton(
                        selected = addMode == 1,
                        onClick = { addMode = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("add_mode_bulk_csv_tab")
                    ) {
                        Text("Bulk CSV")
                    }
                }
            }

            if (!isEdit && prefillCandidate == null && onImportCsv != null && addMode == 1) {
                BulkCsvImporterContent(
                    firms = firms,
                    initialFirmId = defaultFirmId,
                    existingEmployees = existingEmployees,
                    isSaving = isSaving,
                    modifier = Modifier.weight(1f),
                    onImport = onImportCsv
                )
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
            // Photo Picker Section
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EmployeeAvatar(
                        fullName = fullName.ifBlank { "New Crew" },
                        photoBase64 = photoBase64,
                        size = 72.dp,
                        modifier = Modifier.clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Employee Photo",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Auto-compressed for fast cloud backup & sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.testTag("pick_photo_button")
                            ) {
                                Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (photoBase64.isBlank()) "Choose Photo" else "Change")
                            }
                            if (photoBase64.isNotBlank()) {
                                TextButton(onClick = { photoBase64 = "" }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Remove")
                                }
                            }
                        }
                    }
                }
            }

            // Basic Info
            FormCard("Firm & Basic Information") {
                Text("Assigned Firm", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    firms.forEach { firm ->
                        FilterChip(
                            selected = selectedFirmId == firm.id,
                            onClick = {
                                selectedFirmId = firm.id
                                if (!empCodeManuallyEdited) {
                                    empCode = PayrollFormatters.generateNextEmpCodeForFirm(
                                        allEmployees = existingEmployees,
                                        firmId = firm.id,
                                        firmShortCode = firm.shortCode,
                                        firmName = firm.companyName
                                    )
                                }
                            },
                            label = { Text(DefaultFirms.shortLabelFor(firm)) },
                            modifier = Modifier.testTag("form_firm_${firm.id}")
                        )
                    }
                }
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it; validationError = null },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("emp_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = empCode,
                        onValueChange = {
                            empCode = it
                            empCodeManuallyEdited = true
                        },
                        label = { Text("Emp Code") },
                        supportingText = {
                            if (!isEdit) {
                                Text(
                                    if (!empCodeManuallyEdited) "Next for ${DefaultFirms.shortLabelFor(selectedFirm)}"
                                    else "Custom code (suggested: $computedNextCode)"
                                )
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(0.46f)
                            .testTag("emp_code_input")
                    )
                    OutlinedTextField(
                        value = designation,
                        onValueChange = { designation = it },
                        label = { Text("Role / Trade") },
                        placeholder = { Text("Electrician") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(0.54f)
                            .testTag("emp_designation_input")
                    )
                }
                OutlinedTextField(
                    value = department,
                    onValueChange = { department = it },
                    label = { Text("Department") },
                    placeholder = { Text("Maintenance") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                SiteDropdownField(
                    label = "Contract Site *",
                    selectedSite = siteLocation,
                    availableSites = firmSites,
                    onSiteSelected = { siteLocation = it },
                    allowAddNew = true,
                    onAddNewSite = { newSite ->
                        onAddSiteToFirm?.invoke(selectedFirm, newSite)
                    },
                    placeholder = "Select site for ${DefaultFirms.shortLabelFor(selectedFirm)}",
                    supportingText = "Pick from dropdown or tap + Add New Site… (prevents spelling duplicates)",
                    testTag = "emp_site_dropdown"
                )
                Text("Status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EmploymentStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.label) }
                        )
                    }
                }
            }

            // Dates & Contact
            FormCard("Dates & Contact") {
                DatePickerField(
                    label = "Date of Joining",
                    isoDate = dateOfJoining,
                    onDateSelected = { dateOfJoining = it },
                    testTag = "emp_doj_picker"
                )
                DatePickerField(
                    label = "Date of Birth",
                    isoDate = dateOfBirth,
                    onDateSelected = { dateOfBirth = it },
                    testTag = "emp_dob_picker"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = mobileNumber,
                        onValueChange = { mobileNumber = it.filter { ch -> ch.isDigit() || ch == '+' }.take(15) },
                        label = { Text("Mobile Number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("emp_mobile_input")
                    )
                    OutlinedTextField(
                        value = emergencyContact,
                        onValueChange = { emergencyContact = it.filter { ch -> ch.isDigit() || ch == '+' }.take(15) },
                        label = { Text("Emergency No.") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Male", "Female", "Other").forEach { g ->
                        FilterChip(
                            selected = gender == g,
                            onClick = { gender = if (gender == g) "" else g },
                            label = { Text(g) }
                        )
                    }
                }
                OutlinedTextField(
                    value = fatherOrSpouseName,
                    onValueChange = { fatherOrSpouseName = it.take(100) },
                    label = { Text("Father / Spouse Name (Optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Blood Group (Optional — printed on Gate Pass ID)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("A+", "A-", "B+", "B-", "O+", "O-", "AB+", "AB-").forEach { bg ->
                            FilterChip(
                                selected = bloodGroup == bg,
                                onClick = { bloodGroup = if (bloodGroup == bg) "" else bg },
                                label = { Text(bg) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(250) },
                    label = { Text("Residential Address") },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // KYC & Statutory
            FormCard("KYC & Statutory IDs") {
                OutlinedTextField(
                    value = aadhaarNumber,
                    onValueChange = { aadhaarNumber = it.filter { ch -> ch.isDigit() }.take(12) },
                    label = { Text("Aadhaar Number (12 digits)") },
                    supportingText = {
                        if (aadhaarNumber.isNotEmpty()) {
                            Text(PayrollFormatters.formatAadhaarGrouped(aadhaarNumber))
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("emp_aadhaar_input")
                )
                OutlinedTextField(
                    value = panNumber,
                    onValueChange = { panNumber = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(10) },
                    label = { Text("PAN Number (10 chars)") },
                    placeholder = { Text("ABCDE1234F") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("emp_pan_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = uanNumber,
                        onValueChange = { uanNumber = it.filter { ch -> ch.isDigit() }.take(12) },
                        label = { Text("PF UAN (Optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = esiNumber,
                        onValueChange = { esiNumber = it.take(20) },
                        label = { Text("ESI No. (Optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Bank Details
            FormCard("Bank Details") {
                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it.take(80) },
                    label = { Text("Bank Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = bankAccountNumber,
                        onValueChange = { bankAccountNumber = it.filter { ch -> ch.isDigit() }.take(24) },
                        label = { Text("Account Number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = ifscCode,
                        onValueChange = { ifscCode = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(11) },
                        label = { Text("IFSC Code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(0.8f)
                    )
                }
            }

            // Monthly Salary Template
            FormCard("Default Monthly Salary (INR)") {
                Text(
                    text = "Pre-fills automatically whenever you generate a salary slip.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = baseSalary,
                    onValueChange = { baseSalary = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Basic Salary (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("emp_basic_salary_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = hraAmount,
                        onValueChange = { hraAmount = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("HRA (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = otherAllowance,
                        onValueChange = { otherAllowance = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Allowances (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(500) },
                    label = { Text("Notes / Remarks") },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Separate Actual vs Compliance Daily Rates
            FormCard("Skill Level & Daily Wage Rates") {
                val scopedSkills = remember(skillLevels, selectedFirmId, siteLocation) {
                    skillLevels.filter { it.matchesFirmAndSite(selectedFirmId, siteLocation) }
                        .sortedByDescending { it.scopeRank(selectedFirmId, siteLocation) }
                }
                if (scopedSkills.isNotEmpty()) {
                    val skillDropdownOptions = remember(scopedSkills) {
                        listOf(FilterDropdownOption("", "No Skill Tier Linked")) +
                            scopedSkills.map { sk ->
                                val siteSuffix = if (sk.isSiteSpecific) " (${DefaultSites.canonicalSiteName(sk.siteLocation)})" else ""
                                val rateSub = buildList {
                                    if (sk.actualDailyRate > 0) add("Act ₹${PayrollFormatters.formatNumber(sk.actualDailyRate)}")
                                    if (sk.complianceDailyRate > 0) add("Comp ₹${PayrollFormatters.formatNumber(sk.complianceDailyRate)}")
                                }.joinToString(" • ").ifEmpty { null }
                                FilterDropdownOption(
                                    value = sk.id,
                                    label = "${sk.name}$siteSuffix",
                                    subtitle = rateSub
                                )
                            }
                    }
                    CompactFilterDropdown(
                        label = "Skill Level (auto-fills Designation & rates)",
                        selectedValue = selectedSkillLevelId,
                        options = skillDropdownOptions,
                        onSelect = { nextId ->
                            if (nextId.isBlank()) {
                                selectedSkillLevelId = ""
                                selectedSkillLevelName = ""
                            } else {
                                val sk = scopedSkills.firstOrNull { it.id == nextId }
                                if (sk != null) {
                                    selectedSkillLevelId = sk.id
                                    selectedSkillLevelName = sk.name
                                    designation = sk.name
                                    if (sk.actualDailyRate > 0.0) actualDailyRate = PayrollFormatters.formatNumber(sk.actualDailyRate)
                                    if (sk.actualOtHourlyRate > 0.0) actualOtHourlyRate = PayrollFormatters.formatNumber(sk.actualOtHourlyRate)
                                    if (sk.complianceDailyRate > 0.0) complianceDailyRate = PayrollFormatters.formatNumber(sk.complianceDailyRate)
                                    if (sk.complianceOtHourlyRate > 0.0) complianceOtHourlyRate = PayrollFormatters.formatNumber(sk.complianceOtHourlyRate)
                                    if (sk.complianceBreakup.isConfigured) {
                                        breakupDraft = ComplianceBreakupDraft.fromBreakup(sk.complianceBreakup)
                                    }
                                }
                            }
                        },
                        isHighlighted = selectedSkillLevelId.isNotBlank(),
                        testTag = "form_skill_dropdown"
                    )
                    if (selectedSkillLevelName.isNotBlank()) {
                        Text(
                            text = "Rates linked to \"$selectedSkillLevelName\" — you can still adjust manually below.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = "Kept separate so Actual Labour Payment and Compliance sheets never mix.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Actual Labour Payment Rate", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = actualDailyRate,
                        onValueChange = { actualDailyRate = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Daily Rate (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = actualOtHourlyRate,
                        onValueChange = { actualOtHourlyRate = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("OT / Hr (Opt)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Compliance Salary Sheet Rate", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = complianceDailyRate,
                        onValueChange = { complianceDailyRate = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Daily Rate (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = complianceOtHourlyRate,
                        onValueChange = { complianceOtHourlyRate = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("OT / Hr (Opt)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                ComplianceBreakupEditorSection(
                    draft = breakupDraft,
                    onDraftChange = { next ->
                        breakupDraft = next
                        val nextTot = next.total
                        if (nextTot > 0.0) {
                            complianceDailyRate = PayrollFormatters.formatNumber(nextTot)
                        }
                    },
                    previouslyAssignedDailyRate = existingEmployee?.complianceDailyRate?.takeIf { it > 0.0 }
                        ?: complianceDailyRate.toDoubleOrNull() ?: 0.0,
                    customComponents = customComponents
                )
                Text("Statutory Applicability", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = pfApplicable, onClick = { pfApplicable = !pfApplicable }, label = { Text("PF") })
                    FilterChip(selected = esicApplicable, onClick = { esicApplicable = !esicApplicable }, label = { Text("ESIC") })
                    FilterChip(selected = ptrcApplicable, onClick = { ptrcApplicable = !ptrcApplicable }, label = { Text("PTRC") })
                    FilterChip(selected = mlwfApplicable, onClick = { mlwfApplicable = !mlwfApplicable }, label = { Text("MLWF") })
                }
            }

            // Document Vault Upload Section (attach Aadhaar, PAN, Passbook right during registration)
            FormCard(title = "Identity & Bank Documents (Optional)") {
                Text(
                    text = "Attach photos now — they are saved automatically to the worker's Document Vault.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EmployeeDocType.entries.forEach { docType ->
                        val activeBase64 = pendingDocUploads[docType]
                            ?: if (docType in deletedDocTypes) null else existingDocsMap[docType]?.imageBase64
                        val bitmap = remember(activeBase64) {
                            activeBase64?.takeIf { it.isNotBlank() }?.let { PhotoUtils.decodeBase64ToImageBitmap(it) }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (activeBase64 != null) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(
                                1.dp,
                                if (activeBase64 != null) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    activeDocSlot = docType
                                    docPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("form_doc_slot_${docType.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (bitmap != null) {
                                    Image(
                                        bitmap = bitmap,
                                        contentDescription = docType.label,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.UploadFile,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(docType.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        if (activeBase64 != null) {
                                            Icon(
                                                Icons.Rounded.CheckCircle,
                                                contentDescription = "Attached",
                                                tint = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (activeBase64 != null) "Attached • Tap to replace" else "Tap to upload photo",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        activeDocSlot = docType
                                        docPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.AddAPhoto,
                                        contentDescription = "Attach ${docType.label}",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (activeBase64 != null) {
                                    IconButton(
                                        onClick = { startLocalOcr(docType, activeBase64) },
                                        enabled = scanningDocType == null,
                                        modifier = Modifier.testTag("form_scan_ocr_${docType.name.lowercase()}")
                                    ) {
                                        if (scanningDocType == docType) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(
                                                Icons.Rounded.DocumentScanner,
                                                contentDescription = "Scan ${docType.label} OCR",
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            pendingDocUploads = pendingDocUploads - docType
                                            if (existingDocsMap.containsKey(docType)) {
                                                deletedDocTypes = deletedDocTypes + docType
                                            }
                                        }
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove ${docType.label}",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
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
                onClick = {
                    val trimmedName = fullName.trim()
                    if (trimmedName.isEmpty()) {
                        validationError = "Please enter the employee's full name."
                        return@Button
                    }
                    if (aadhaarNumber.isNotEmpty() && aadhaarNumber.length != 12) {
                        validationError = "Aadhaar number should be exactly 12 digits."
                        return@Button
                    }
                    if (panNumber.isNotEmpty() && panNumber.length != 10) {
                        validationError = "PAN number should be exactly 10 characters."
                        return@Button
                    }
                    validationError = null
                    val breakup = breakupDraft.toBreakup()
                    val finalCompDaily = if (breakup.total > 0.0) breakup.total else (complianceDailyRate.toDoubleOrNull() ?: 0.0)
                    val model = Employee(
                        id = existingEmployee?.id.orEmpty(),
                        firmId = selectedFirm.id,
                        firmName = selectedFirm.companyName,
                        empCode = empCode.trim(),
                        fullName = trimmedName,
                        designation = designation.trim(),
                        department = department.trim(),
                        siteLocation = DefaultSites.canonicalSiteName(siteLocation),
                        employmentStatus = status.name,
                        dateOfJoining = dateOfJoining,
                        dateOfBirth = dateOfBirth,
                        gender = gender,
                        mobileNumber = mobileNumber.trim(),
                        emergencyContact = emergencyContact.trim(),
                        aadhaarNumber = aadhaarNumber,
                        panNumber = panNumber.trim().uppercase(),
                        uanNumber = uanNumber.trim(),
                        esiNumber = esiNumber.trim(),
                        bankName = bankName.trim(),
                        bankAccountNumber = bankAccountNumber.trim(),
                        ifscCode = ifscCode.trim().uppercase(),
                        address = address.trim(),
                        baseMonthlySalary = baseSalary.toDoubleOrNull() ?: 0.0,
                        hraAmount = hraAmount.toDoubleOrNull() ?: 0.0,
                        otherAllowance = otherAllowance.toDoubleOrNull() ?: 0.0,
                        actualDailyRate = actualDailyRate.toDoubleOrNull() ?: 0.0,
                        actualOtHourlyRate = actualOtHourlyRate.toDoubleOrNull() ?: 0.0,
                        complianceDailyRate = finalCompDaily,
                        complianceOtHourlyRate = complianceOtHourlyRate.toDoubleOrNull() ?: 0.0,
                        skillLevelId = selectedSkillLevelId,
                        skillLevelName = selectedSkillLevelName,
                        pfApplicable = pfApplicable,
                        esicApplicable = esicApplicable,
                        ptrcApplicable = ptrcApplicable,
                        mlwfApplicable = mlwfApplicable,
                        actualPfPctOverride = existingEmployee?.actualPfPctOverride ?: -1.0,
                        actualEsicPctOverride = existingEmployee?.actualEsicPctOverride ?: -1.0,
                        actualPtrcOverride = existingEmployee?.actualPtrcOverride ?: -1.0,
                        actualMlwfOverride = existingEmployee?.actualMlwfOverride ?: -1.0,
                        compPfPctOverride = existingEmployee?.compPfPctOverride ?: -1.0,
                        compEsicPctOverride = existingEmployee?.compEsicPctOverride ?: -1.0,
                        compPtrcOverride = existingEmployee?.compPtrcOverride ?: -1.0,
                        compMlwfOverride = existingEmployee?.compMlwfOverride ?: -1.0,
                        photoBase64 = photoBase64,
                        notes = notes.trim(),
                        isPinned = existingEmployee?.isPinned ?: false,
                        bloodGroup = bloodGroup.trim().uppercase(),
                        fatherOrSpouseName = fatherOrSpouseName.trim()
                    )
                    val prevCompRate = existingEmployee?.complianceDailyRate ?: 0.0
                    if (prevCompRate > 0.0 && breakup.total > 0.0 && abs(breakup.total - prevCompRate) > 0.01) {
                        pendingSaveEmployee = model
                        showCompMismatchDialog = true
                        return@Button
                    }
                    onSaveBreakup?.invoke(breakup)
                    if (onSaveWithDocs != null) {
                        onSaveWithDocs(model, pendingDocUploads, deletedDocTypes)
                    } else {
                        onSave(model)
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_employee_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Saving...")
                } else {
                    Text(
                        if (isEdit) "Save Changes" else "Add Employee",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    pendingOcrResult?.let { ocr ->
        KycOcrReviewDialog(
            result = ocr,
            currentValues = mapOf(
                "fullName" to fullName,
                "fatherOrSpouseName" to fatherOrSpouseName,
                "dateOfBirth" to dateOfBirth,
                "gender" to gender,
                "aadhaarNumber" to aadhaarNumber,
                "panNumber" to panNumber,
                "bankName" to bankName,
                "bankAccountNumber" to bankAccountNumber,
                "ifscCode" to ifscCode,
                "address" to address
            ),
            onDismiss = { pendingOcrResult = null },
            onApply = { checked ->
                checked["fullName"]?.let { fullName = it }
                checked["fatherOrSpouseName"]?.let { fatherOrSpouseName = it }
                checked["dateOfBirth"]?.let { dateOfBirth = PayrollFormatters.normalizeDateToIso(it) }
                checked["gender"]?.let { gender = it }
                checked["aadhaarNumber"]?.let { aadhaarNumber = it.filter { c -> c.isDigit() }.take(12) }
                checked["panNumber"]?.let { panNumber = it.uppercase().take(10) }
                checked["bankName"]?.let { bankName = it }
                checked["bankAccountNumber"]?.let { bankAccountNumber = it }
                checked["ifscCode"]?.let { ifscCode = it.uppercase().take(11) }
                checked["address"]?.let { address = it }
                pendingOcrResult = null
            }
        )
    }

    if (showCompMismatchDialog && pendingSaveEmployee != null) {
        val breakup = breakupDraft.toBreakup()
        ComplianceRateMismatchConfirmDialog(
            title = "Confirm Compliance Rate Change",
            previousRate = existingEmployee?.complianceDailyRate ?: 0.0,
            newBreakupTotal = breakup.total,
            extraNote = "This updates the worker's Compliance rate and breakup for Compliance sheets & slips only.",
            onDismiss = {
                showCompMismatchDialog = false
                pendingSaveEmployee = null
            },
            onConfirm = {
                val model = pendingSaveEmployee!!
                showCompMismatchDialog = false
                pendingSaveEmployee = null
                onSaveBreakup?.invoke(breakup)
                if (onSaveWithDocs != null) {
                    onSaveWithDocs(model, pendingDocUploads, deletedDocTypes)
                } else {
                    onSave(model)
                }
            }
        )
    }

    if (showDeleteDialog && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Remove Employee?") },
            text = { Text("This removes ${existingEmployee?.fullName} from your crew directory. Existing salary slips remain safely archived.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete()
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun FormCard(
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
