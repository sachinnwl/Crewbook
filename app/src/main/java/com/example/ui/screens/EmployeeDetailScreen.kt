package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.FileProvider
import android.util.Base64
import java.io.File
import com.example.data.model.AdvanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.Employee
import com.example.data.model.EmployeeDoc
import com.example.data.model.EmployeeDocType
import androidx.compose.material.icons.rounded.HealthAndSafety
import com.example.data.model.PayrollFormatters
import com.example.data.model.PpeIssue
import com.example.data.model.PpeStatus
import com.example.data.model.DefaultSites
import com.example.data.model.SalarySlip
import com.example.data.model.SkillLevel
import com.example.ui.components.EmployeeAvatar
import com.example.ui.components.EmployeeShareSheet
import com.example.ui.components.EmploymentStatusPill
import com.example.ui.components.FirmBadge
import com.example.ui.components.HrLetterCompletionDialog
import com.example.ui.components.MonoInfoRow
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.SectionHeader
import com.example.ui.components.KycOcrReviewDialog
import com.example.ui.theme.JetBrainsMono
import com.example.util.EmployeeShareExporter
import com.example.util.HrLetterType
import com.example.util.HrLettersPdfGenerator
import com.example.util.KycOcrEngine
import com.example.util.KycOcrResult
import com.example.util.PayrollCalculator
import com.example.util.PhotoUtils
import com.example.util.SalarySlipPdfGenerator
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.CircularProgressIndicator
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmployeeDetailScreen(
    employee: Employee?,
    firms: List<BusinessProfile> = emptyList(),
    skillLevels: List<SkillLevel> = emptyList(),
    slips: List<SalarySlip>,
    advances: List<AdvanceEntry> = emptyList(),
    employeeDocs: List<EmployeeDoc> = emptyList(),
    ppeIssues: List<PpeIssue> = emptyList(),
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: (Employee) -> Unit = {},
    onGenerateSlip: () -> Unit,
    onOpenAdvances: () -> Unit = {},
    onOpenPpeLog: () -> Unit = {},
    onOpenLifecycle: () -> Unit = {},
    onOpenHrLetters: () -> Unit = {},
    onSaveEmployee: (Employee, (String) -> Unit) -> Unit = { _, cb -> cb("") },
    onAddSiteToFirm: (BusinessProfile, String) -> Unit = { _, _ -> },
    onSaveDoc: (EmployeeDocType, String) -> Unit = { _, _ -> },
    onDeleteDoc: (EmployeeDocType) -> Unit = {},
    onApplyOcrFields: (Map<String, String>) -> Unit = {},
    onShareSlip: (SalarySlip) -> Unit,
    onPreviewSlip: (SalarySlip) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showFullAadhaar by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showPromoteDialog by remember { mutableStateOf(false) }
    var isPromoting by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(0) } // 0 = Overview, 1 = Pay & Bank, 2 = PF & Docs
    var pendingDocType by remember { mutableStateOf<EmployeeDocType?>(null) }
    var previewDoc by remember { mutableStateOf<EmployeeDoc?>(null) }
    var scanningDocType by remember { mutableStateOf<EmployeeDocType?>(null) }
    var pendingOcrResult by remember { mutableStateOf<KycOcrResult?>(null) }

    fun startLocalOcr(docType: EmployeeDocType, base64: String) {
        if (scanningDocType != null || base64.isBlank()) return
        scanningDocType = docType
        scope.launch {
            val res = KycOcrEngine.scanBase64(docType, base64)
            scanningDocType = null
            res.onSuccess { ocr ->
                pendingOcrResult = ocr
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "OCR scan failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val type = pendingDocType
        pendingDocType = null
        if (uri != null && type != null) {
            scope.launch {
                val res = PhotoUtils.encodeUriToDocumentBase64(context, uri)
                res.onSuccess { encoded ->
                    onSaveDoc(type, encoded)
                    startLocalOcr(type, encoded)
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Could not load document photo", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val pendingAdvanceBalance = remember(employee?.id, advances) {
        if (employee == null) 0.0 else PayrollCalculator.advanceBalanceFor(employee.id, advances)
    }
    val docsByType = remember(employeeDocs) {
        employeeDocs.associateBy { it.docTypeEnum }
    }

    fun copyToClipboard(label: String, text: String) {
        if (text.isBlank()) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Employee Profile", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (employee != null) {
                        IconButton(
                            onClick = { onTogglePin(employee) },
                            modifier = Modifier.testTag("detail_pin_button")
                        ) {
                            Icon(
                                imageVector = if (employee.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (employee.isPinned) "Unpin from Home" else "Pin to Home",
                                tint = if (employee.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showShareSheet = true },
                            modifier = Modifier.testTag("detail_share_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share employee details")
                        }
                        IconButton(onClick = onEdit, modifier = Modifier.testTag("detail_edit_button")) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit employee")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        if (employee == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Employee record not found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact Profile Hero Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            EmployeeAvatar(
                                fullName = employee.fullName,
                                photoBase64 = employee.photoBase64,
                                size = 60.dp
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = employee.fullName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = listOf(HrLettersPdfGenerator.resolveEffectiveDesignation(employee), employee.siteLocation)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • ")
                                        .ifBlank { "Manpower & Maintenance Staff" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    EmploymentStatusPill(status = employee.statusEnum)
                                    if (employee.skillLevelName.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = employee.skillLevelName,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (employee.firmName.isNotBlank()) {
                                        FirmBadge(firmName = employee.firmName)
                                    }
                                    if (employee.empCode.isNotBlank()) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(999.dp)
                                        ) {
                                            Text(
                                                text = employee.empCode,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Compact Rate Strip (immediately answers owner's pay check)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RateMiniChip(
                                label = "ACTUAL",
                                daily = employee.actualDailyRate,
                                otHourly = employee.actualOtHourlyRate,
                                modifier = Modifier.weight(1f)
                            )
                            RateMiniChip(
                                label = "COMPLIANCE",
                                daily = employee.complianceDailyRate,
                                otHourly = employee.complianceOtHourlyRate,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showShareSheet = true },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_hero_share_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onGenerateSlip,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_generate_slip_button")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Salary Slip", maxLines = 1)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (employee.mobileNumber.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${employee.mobileNumber}"))
                                        context.startActivity(intent)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("detail_call_button")
                                ) {
                                    Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Call", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val digits = employee.mobileNumber.filter { it.isDigit() }.let {
                                            if (it.length == 12 && it.startsWith("91")) it.substring(2)
                                            else if (it.length >= 10) it.takeLast(10) else it
                                        }
                                        if (digits.length == 10) {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/91$digits"))
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }.onFailure {
                                                Toast.makeText(context, "Could not open WhatsApp", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("WhatsApp", maxLines = 1)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val firmsById = firms.associateBy { it.id }
                                        val res = EmployeeShareExporter.exportIdCardsPdf(
                                            context = context,
                                            employees = listOf(employee),
                                            firmsById = firmsById
                                        )
                                        res.fold(
                                            onSuccess = { file ->
                                                EmployeeShareExporter.shareFile(
                                                    context,
                                                    file,
                                                    "application/pdf",
                                                    "${employee.fullName} Gate Pass ID"
                                                )
                                            },
                                            onFailure = {
                                                Toast.makeText(context, it.message ?: "Failed to build ID card", Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_idcard_button")
                            ) {
                                Icon(Icons.Rounded.Badge, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ID Card", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Segmented Tabs: Overview | Pay & Bank | PF & Docs
            item {
                val tabs = listOf("Overview", "Pay & Bank", "PF & Docs")
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("detail_tabs_row")
                ) {
                    tabs.forEachIndexed { index, label ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                            onClick = { activeTab = index },
                            selected = activeTab == index,
                            modifier = Modifier.testTag("detail_tab_$index")
                        ) {
                            Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            when (activeTab) {
                0 -> {
                    item {
                        DetailSectionCard(title = "Work & Personal") {
                            MonoInfoRow(label = "SITE / LOCATION", value = employee.siteLocation)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MonoInfoRow(label = "DEPARTMENT", value = employee.department)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MonoInfoRow(
                                label = "MOBILE NUMBER",
                                value = employee.mobileNumber,
                                trailingContent = {
                                    if (employee.mobileNumber.isNotBlank()) {
                                        IconButton(onClick = { copyToClipboard("Mobile", employee.mobileNumber) }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy mobile", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            )
                            if (employee.emergencyContact.isNotBlank()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MonoInfoRow(
                                    label = "EMERGENCY CONTACT",
                                    value = employee.emergencyContact,
                                    trailingContent = {
                                        IconButton(onClick = { copyToClipboard("Emergency Contact", employee.emergencyContact) }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy emergency contact", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                )
                            }
                            if (employee.fatherOrSpouseName.isNotBlank()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MonoInfoRow(label = "FATHER / SPOUSE", value = employee.fatherOrSpouseName)
                            }
                            if (employee.bloodGroup.isNotBlank()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MonoInfoRow(label = "BLOOD GROUP", value = employee.bloodGroup)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MonoInfoRow(
                                label = "DATE OF JOINING",
                                value = PayrollFormatters.formatReadableDate(employee.dateOfJoining),
                                trailingContent = {
                                    if (employee.dateOfJoining.isNotBlank()) {
                                        IconButton(onClick = { copyToClipboard("DOJ", employee.dateOfJoining) }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy DOJ", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MonoInfoRow(
                                label = "DATE OF BIRTH",
                                value = PayrollFormatters.formatReadableDate(employee.dateOfBirth),
                                trailingContent = {
                                    if (employee.dateOfBirth.isNotBlank()) {
                                        IconButton(onClick = { copyToClipboard("DOB", PayrollFormatters.formatReadableDate(employee.dateOfBirth)) }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy DOB", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            )
                            if (employee.gender.isNotBlank()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MonoInfoRow(label = "GENDER", value = employee.gender)
                            }
                            if (employee.address.isNotBlank()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MonoInfoRow(label = "ADDRESS", value = employee.address)
                            }
                        }
                    }

                    if (employee.notes.isNotBlank()) {
                        item {
                            DetailSectionCard(title = "Revision & Contractor Notes") {
                                Text(
                                    text = employee.notes,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                        }
                    }

                    val unreturnedPpe = ppeIssues.filter { it.statusEnum == PpeStatus.ISSUED }
                    if (unreturnedPpe.isNotEmpty()) {
                        item {
                            val totalQty = unreturnedPpe.sumOf { it.quantity.coerceAtLeast(1) }
                            val totalVal = unreturnedPpe.sumOf { it.totalCost }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.HealthAndSafety,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Unreturned PPE / Gear",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                        Text(
                                            text = "$totalQty ${if (totalQty == 1) "item" else "items"}" +
                                                if (totalVal > 0.0) " • ${PayrollFormatters.formatInr(totalVal)}" else "",
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onOpenPpeLog,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.testTag("detail_ppe_log_button")
                                    ) {
                                        Text("View", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        DetailSectionCard(title = "Lifecycle & HR Documents") {
                            Button(
                                onClick = { showPromoteDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .testTag("detail_promote_hike_button")
                            ) {
                                Icon(Icons.Rounded.TrendingUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Promote / Salary Hike Letter", maxLines = 1)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenLifecycle,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("detail_lifecycle_button")
                                ) {
                                    Text("Transfer / F&F", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onOpenHrLetters,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("detail_hr_letters_button")
                                ) {
                                    Text("HR Letters", maxLines = 1)
                                }
                            }
                            if (employee.dateOfExit.isNotBlank() || employee.lastTransferDate.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    buildList {
                                        if (employee.lastTransferDate.isNotBlank()) add("Last transfer: ${PayrollFormatters.formatReadableDate(employee.lastTransferDate)}")
                                        if (employee.dateOfExit.isNotBlank()) add("Exit: ${PayrollFormatters.formatReadableDate(employee.dateOfExit)}")
                                        if (employee.uanNumber.isNotBlank() && employee.dateOfExit.isNotBlank()) add(if (employee.epfoExitMarked) "EPFO ✓" else "EPFO pending")
                                        if (employee.esiNumber.isNotBlank() && employee.dateOfExit.isNotBlank()) add(if (employee.esicExitMarked) "ESIC ✓" else "ESIC pending")
                                    }.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        DetailSectionCard(title = "Daily & OT Rates") {
                            MonoInfoRow(
                                label = "ACTUAL DAILY RATE",
                                value = if (employee.actualDailyRate > 0.0) "${PayrollFormatters.formatInr(employee.actualDailyRate)} / day" else "Not set"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MonoInfoRow(
                                label = "ACTUAL OT HOURLY RATE",
                                value = if (employee.actualOtHourlyRate > 0.0) "${PayrollFormatters.formatInr(employee.actualOtHourlyRate)} / hr" else "Not set"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MonoInfoRow(
                                label = "COMPLIANCE DAILY RATE",
                                value = if (employee.complianceDailyRate > 0.0) "${PayrollFormatters.formatInr(employee.complianceDailyRate)} / day" else "Not set"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MonoInfoRow(
                                label = "COMPLIANCE OT HOURLY RATE",
                                value = if (employee.complianceOtHourlyRate > 0.0) "${PayrollFormatters.formatInr(employee.complianceOtHourlyRate)} / hr" else "Not set"
                            )
                        }
                    }

                    // Live Advance Balance Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Payments,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Advance Balance",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = PayrollFormatters.formatInr(pendingAdvanceBalance),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenAdvances,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("detail_log_advance_button")
                                ) {
                                    Text("Log / Ledger", maxLines = 1)
                                }
                            }
                        }
                    }

                    if (employee.totalPackageMonthly > 0.0) {
                        item {
                            DetailSectionCard(title = "Monthly Salary Template") {
                                MonoInfoRow(label = "BASIC SALARY", value = PayrollFormatters.formatInr(employee.baseMonthlySalary))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MonoInfoRow(label = "HRA", value = PayrollFormatters.formatInr(employee.hraAmount))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MonoInfoRow(label = "OTHER ALLOWANCE", value = PayrollFormatters.formatInr(employee.otherAllowance))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MonoInfoRow(
                                    label = "TOTAL MONTHLY PACKAGE",
                                    value = PayrollFormatters.formatInr(employee.totalPackageMonthly)
                                )
                            }
                        }
                    }

                    item {
                        DetailSectionCard(title = "Bank Details") {
                            MonoInfoRow(label = "BANK NAME", value = employee.bankName)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MonoInfoRow(
                                label = "ACCOUNT NUMBER",
                                value = employee.bankAccountNumber,
                                trailingContent = {
                                    if (employee.bankAccountNumber.isNotBlank()) {
                                        IconButton(onClick = { copyToClipboard("Account Number", employee.bankAccountNumber) }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy account number", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MonoInfoRow(
                                label = "IFSC CODE",
                                value = employee.ifscCode,
                                trailingContent = {
                                    if (employee.ifscCode.isNotBlank()) {
                                        IconButton(onClick = { copyToClipboard("IFSC", employee.ifscCode) }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy IFSC", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            )
                        }
                    }

                    item {
                        SectionHeader(
                            title = "Salary Slip History (${slips.size})",
                            actionLabel = "Generate",
                            onActionClick = onGenerateSlip
                        )
                    }

                    if (slips.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.ReceiptLong,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "No salary slips generated for ${employee.fullName} yet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(slips, key = { it.id }) { slip ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPreviewSlip(slip) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = slip.periodLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        PaymentStatusPill(status = slip.paymentStatusEnum)
                                    }
                                    Text(
                                        text = PayrollFormatters.formatInr(slip.netPay),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold
                                    )
                                    IconButton(onClick = { onShareSlip(slip) }) {
                                        Icon(
                                            Icons.Rounded.Share,
                                            contentDescription = "Share ${slip.periodLabel} slip PDF",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    item {
                        DetailSectionCard(title = "Statutory & PF / ESIC") {
                            MonoInfoRow(
                                label = "PF UAN NUMBER",
                                value = employee.uanNumber,
                                trailingContent = {
                                    if (employee.uanNumber.isNotBlank()) {
                                        IconButton(onClick = { copyToClipboard("UAN", employee.uanNumber) }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy UAN", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MonoInfoRow(
                                label = "ESI IP NUMBER",
                                value = employee.esiNumber,
                                trailingContent = {
                                    if (employee.esiNumber.isNotBlank()) {
                                        IconButton(onClick = { copyToClipboard("ESIC IP", employee.esiNumber) }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy ESIC IP", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MonoInfoRow(
                                label = "DEDUCTION FLAGS",
                                value = listOfNotNull(
                                    if (employee.pfApplicable) "PF ✓" else "PF Off",
                                    if (employee.esicApplicable) "ESI ✓" else "ESI Off",
                                    if (employee.ptrcApplicable) "PTRC ✓" else "PTRC Off",
                                    if (employee.mlwfApplicable) "MLWF ✓" else "MLWF Off"
                                ).joinToString("  •  ")
                            )
                        }
                    }

                    // 3-Slot Zero-Permission Document Photo Vault
                    item {
                        DetailSectionCard(title = "Document Photo Vault") {
                            Text(
                                text = "Store Aadhaar, PAN, and Bank Passbook photos securely in the cloud.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            EmployeeDocType.entries.forEach { docType ->
                                val existing = docsByType[docType]
                                val thumb = remember(existing?.imageBase64) {
                                    existing?.imageBase64?.takeIf { it.isNotBlank() }?.let {
                                        PhotoUtils.decodeBase64ToImageBitmap(it)
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clickable {
                                            if (existing != null) previewDoc = existing
                                            else {
                                                pendingDocType = docType
                                                docPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (thumb != null) {
                                            Image(
                                                bitmap = thumb,
                                                contentDescription = docType.label,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Rounded.AddAPhoto,
                                                    contentDescription = "Add ${docType.label}",
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(docType.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = if (existing != null) "Tap to preview or share" else "Tap to attach photo",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = {
                                            pendingDocType = docType
                                            docPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }) {
                                            Icon(
                                                Icons.Rounded.AddAPhoto,
                                                contentDescription = "Upload ${docType.label}",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        if (existing != null) {
                                            IconButton(
                                                onClick = { startLocalOcr(docType, existing.imageBase64) },
                                                enabled = scanningDocType == null,
                                                modifier = Modifier.testTag("detail_scan_ocr_${docType.name.lowercase()}")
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
                                            IconButton(onClick = { onDeleteDoc(docType) }) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete ${docType.label}",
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

                    item {
                        DetailSectionCard(title = "Identity KYC") {
                            MonoInfoRow(
                                label = "AADHAAR NUMBER",
                                value = if (showFullAadhaar) {
                                    PayrollFormatters.formatAadhaarGrouped(employee.aadhaarNumber)
                                } else {
                                    PayrollFormatters.maskAadhaar(employee.aadhaarNumber)
                                },
                                trailingContent = {
                                    if (employee.aadhaarNumber.isNotBlank()) {
                                        Row {
                                            IconButton(onClick = { showFullAadhaar = !showFullAadhaar }) {
                                                Icon(
                                                    imageVector = if (showFullAadhaar) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                    contentDescription = if (showFullAadhaar) "Mask Aadhaar" else "Show full Aadhaar",
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            IconButton(onClick = {
                                                copyToClipboard("Aadhaar", employee.aadhaarNumber)
                                            }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ContentCopy,
                                                    contentDescription = "Copy Aadhaar",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MonoInfoRow(
                                label = "PAN NUMBER",
                                value = employee.panNumber,
                                trailingContent = {
                                    if (employee.panNumber.isNotBlank()) {
                                        IconButton(onClick = { copyToClipboard("PAN", employee.panNumber) }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy PAN", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            )
                        }
                    }

                    if (!employee.hasCompleteKyc) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Missing KYC: ${employee.missingKycItems.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (showShareSheet && employee != null) {
        EmployeeShareSheet(
            employees = listOf(employee),
            firms = firms,
            title = "${employee.fullName} Details",
            onDismiss = { showShareSheet = false }
        )
    }

    previewDoc?.let { doc ->
        val bmp = remember(doc.imageBase64) { PhotoUtils.decodeBase64ToImageBitmap(doc.imageBase64) }
        AlertDialog(
            onDismissRequest = { previewDoc = null },
            title = { Text("${doc.docTypeEnum.label}") },
            text = {
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = doc.docTypeEnum.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Text("Unable to preview this document.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        val bytes = Base64.decode(doc.imageBase64, Base64.DEFAULT)
                        val dir = File(context.cacheDir, "salary_slips").apply { mkdirs() }
                        val file = File(dir, "${doc.docTypeEnum.name}_${employee?.empCode ?: "doc"}.jpg")
                        file.writeBytes(bytes)
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "image/jpeg"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(share, "Share ${doc.docTypeEnum.label}"))
                    }.onFailure {
                        Toast.makeText(context, "Could not share photo", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("Share")
                }
            },
            dismissButton = {
                TextButton(onClick = { previewDoc = null }) { Text("Close") }
            }
        )
    }

    pendingOcrResult?.let { ocr ->
        val emp = employee
        KycOcrReviewDialog(
            result = ocr,
            currentValues = mapOf(
                "fullName" to emp?.fullName.orEmpty(),
                "fatherOrSpouseName" to emp?.fatherOrSpouseName.orEmpty(),
                "dateOfBirth" to emp?.dateOfBirth.orEmpty(),
                "gender" to emp?.gender.orEmpty(),
                "aadhaarNumber" to emp?.aadhaarNumber.orEmpty(),
                "panNumber" to emp?.panNumber.orEmpty(),
                "bankName" to emp?.bankName.orEmpty(),
                "bankAccountNumber" to emp?.bankAccountNumber.orEmpty(),
                "ifscCode" to emp?.ifscCode.orEmpty(),
                "address" to emp?.address.orEmpty()
            ),
            onDismiss = { pendingOcrResult = null },
            onApply = { checked ->
                onApplyOcrFields(checked)
                pendingOcrResult = null
            }
        )
    }

    if (showPromoteDialog && employee != null) {
        val firmProfile = remember(firms, employee.firmId) { firms.firstOrNull { it.id == employee.firmId } }
        val availSites = remember(firmProfile, employee.siteLocation) {
            DefaultSites.sitesForFirm(firmProfile, listOf(employee))
        }
        HrLetterCompletionDialog(
            employee = employee,
            firm = firmProfile,
            availableSites = availSites,
            letterType = HrLetterType.PROMOTION,
            skillLevels = skillLevels,
            allowModeSwitch = true,
            isBusy = isPromoting,
            onDismiss = { if (!isPromoting) showPromoteDialog = false },
            onAddNewSite = { newSite -> if (firmProfile != null) onAddSiteToFirm(firmProfile, newSite) },
            onSaveAndGenerateExtended = { res ->
                isPromoting = true
                onSaveEmployee(res.updatedEmployee) { _ ->
                    scope.launch {
                        HrLettersPdfGenerator.generateLetterPdf(
                            context = context,
                            type = res.letterType,
                            profile = firmProfile,
                            employees = listOf(res.updatedEmployee),
                            siteName = res.updatedEmployee.siteLocation.ifBlank { "Contract Site" },
                            clientCompanyName = res.clientCompany,
                            validUntilIso = "",
                            dailyRateNote = "",
                            customRemarks = res.customNote,
                            rateBasis = res.rateBasis,
                            effectiveDateIso = res.effectiveDateIso,
                            prevSkillName = res.prevSkillName,
                            prevDailyRate = res.prevDailyRate
                        ).onSuccess { file ->
                            SalarySlipPdfGenerator.sharePdfFile(
                                context,
                                file,
                                "${res.letterType.label} — ${res.updatedEmployee.fullName}",
                                ""
                            )
                        }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "PDF generation failed", Toast.LENGTH_SHORT).show()
                        }
                        isPromoting = false
                        showPromoteDialog = false
                    }
                }
            }
        )
    }
}

@Composable
private fun DetailSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            content()
        }
    }
}

@Composable
private fun RateMiniChip(
    label: String,
    daily: Double,
    otHourly: Double,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (daily > 0.0) {
                    val otPart = if (otHourly > 0.0) " • OT ₹${PayrollFormatters.formatNumber(otHourly)}/h" else ""
                    "₹${PayrollFormatters.formatNumber(daily)}/d$otPart"
                } else {
                    "Not set"
                },
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
