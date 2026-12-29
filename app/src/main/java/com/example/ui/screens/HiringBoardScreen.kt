package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.model.CandidateStage
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.JobRequisition
import com.example.data.model.PayrollFormatters
import com.example.data.model.RequisitionStatus
import com.example.data.model.RequisitionUrgency
import com.example.data.model.SkillLevel
import com.example.ui.components.CompactFilterDropdown
import com.example.ui.components.DatePickerField
import com.example.ui.components.FilterDropdownOption
import com.example.ui.components.SiteDropdownField
import com.example.ui.theme.JetBrainsMono

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiringBoardScreen(
    firms: List<BusinessProfile>,
    requisitions: List<JobRequisition>,
    candidates: List<Candidate>,
    skillLevels: List<SkillLevel> = emptyList(),
    initialFirmId: String,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSaveRequisition: (JobRequisition) -> Unit,
    onDeleteRequisition: (String) -> Unit,
    onSaveCandidate: (Candidate) -> Unit,
    onDeleteCandidate: (String) -> Unit,
    onHireCandidateToCrew: (Candidate) -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Open Needs, 1 = Candidates
    var activeFirmId by remember { mutableStateOf(initialFirmId) }
    var showReqDialog by remember { mutableStateOf(false) }
    var editingReq by remember { mutableStateOf<JobRequisition?>(null) }
    var showCandidateDialog by remember { mutableStateOf(false) }
    var editingCandidate by remember { mutableStateOf<Candidate?>(null) }
    var pendingDeleteReq by remember { mutableStateOf<JobRequisition?>(null) }
    var pendingDeleteCandidate by remember { mutableStateOf<Candidate?>(null) }

    val filteredReqs = remember(requisitions, activeFirmId) {
        requisitions.filter { activeFirmId == DefaultFirms.ALL_FIRMS_ID || it.firmId == activeFirmId }
    }
    val filteredCandidates = remember(candidates, activeFirmId) {
        candidates.filter { activeFirmId == DefaultFirms.ALL_FIRMS_ID || it.firmId == activeFirmId }
    }
    val openHeadcount = remember(filteredReqs) {
        filteredReqs.filter { it.statusEnum == RequisitionStatus.OPEN }.sumOf { it.remainingCount }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Hiring Board", fontWeight = FontWeight.Bold)
                        Text(
                            text = "$openHeadcount open positions",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("hiring_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    if (activeTab == 0) {
                        editingReq = null
                        showReqDialog = true
                    } else {
                        editingCandidate = null
                        showCandidateDialog = true
                    }
                },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text(if (activeTab == 0) "Add Need" else "Add Candidate") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("hiring_add_fab")
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            SecondaryTabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Open Needs (${filteredReqs.count { it.statusEnum == RequisitionStatus.OPEN }})") },
                    modifier = Modifier.testTag("hiring_tab_needs")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Candidates (${filteredCandidates.size})") },
                    modifier = Modifier.testTag("hiring_tab_candidates")
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = activeFirmId == DefaultFirms.ALL_FIRMS_ID,
                            onClick = { activeFirmId = DefaultFirms.ALL_FIRMS_ID },
                            label = { Text("All Firms") }
                        )
                        firms.forEach { firm ->
                            FilterChip(
                                selected = activeFirmId == firm.id,
                                onClick = { activeFirmId = firm.id },
                                label = { Text(DefaultFirms.shortLabelFor(firm)) }
                            )
                        }
                    }
                }

                if (activeTab == 0) {
                    if (filteredReqs.isEmpty()) {
                        item {
                            EmptyHiringCard(
                                title = "No client manpower needs yet",
                                subtitle = "Add site requirements like \"5 Fitters at Everest\" to track open headcount and daily rate budget."
                            )
                        }
                    } else {
                        items(filteredReqs, key = { it.id }) { req ->
                            RequisitionCard(
                                req = req,
                                firmShort = firms.firstOrNull { it.id == req.firmId }?.let { DefaultFirms.shortLabelFor(it) }.orEmpty(),
                                onEdit = { editingReq = req; showReqDialog = true },
                                onToggleStatus = {
                                    val next = when (req.statusEnum) {
                                        RequisitionStatus.OPEN -> RequisitionStatus.FILLED
                                        RequisitionStatus.FILLED -> RequisitionStatus.CLOSED
                                        RequisitionStatus.CLOSED -> RequisitionStatus.OPEN
                                    }
                                    onSaveRequisition(req.copy(status = next.name))
                                },
                                onDelete = { pendingDeleteReq = req }
                            )
                        }
                    }
                } else {
                    if (filteredCandidates.isEmpty()) {
                        item {
                            EmptyHiringCard(
                                title = "No candidates in pipeline",
                                subtitle = "Log worker leads, mark KYC ready, call or WhatsApp them, and tap \"Hire to Crew\" to onboard."
                            )
                        }
                    } else {
                        items(filteredCandidates, key = { it.id }) { cand ->
                            val linkedReq = requisitions.firstOrNull { it.id == cand.requisitionId }
                            CandidateCard(
                                candidate = cand,
                                linkedNeedLabel = linkedReq?.let { "${it.roleTrade} • ${it.siteLocation}" }.orEmpty(),
                                onStageChange = { stage -> onSaveCandidate(cand.copy(stage = stage.name)) },
                                onCall = {
                                    val num = cand.mobileNumber.filter { it.isDigit() }
                                    if (num.isNotBlank()) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$num")))
                                        }
                                    }
                                },
                                onWhatsApp = {
                                    val num = cand.mobileNumber.filter { it.isDigit() }.takeLast(10)
                                    if (num.length >= 10) {
                                        val msg = Uri.encode("Namaste ${cand.fullName}, regarding ${cand.skillTrade.ifBlank { "job" }} opportunity at ${cand.preferredSite.ifBlank { "our site" }}.")
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/91$num?text=$msg")))
                                        }
                                    }
                                },
                                onHireToCrew = { onHireCandidateToCrew(cand) },
                                onEdit = { editingCandidate = cand; showCandidateDialog = true },
                                onDelete = { pendingDeleteCandidate = cand }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showReqDialog) {
        RequisitionDialog(
            firms = firms,
            skillLevels = skillLevels,
            defaultFirmId = if (activeFirmId == DefaultFirms.ALL_FIRMS_ID) DefaultFirms.UTILITY_ID else activeFirmId,
            existing = editingReq,
            isSaving = isSaving,
            onDismiss = { showReqDialog = false },
            onSave = { req ->
                onSaveRequisition(req)
                showReqDialog = false
            }
        )
    }

    if (showCandidateDialog) {
        CandidateDialog(
            firms = firms,
            requisitions = requisitions.filter { it.statusEnum == RequisitionStatus.OPEN || it.id == editingCandidate?.requisitionId },
            skillLevels = skillLevels,
            defaultFirmId = if (activeFirmId == DefaultFirms.ALL_FIRMS_ID) DefaultFirms.UTILITY_ID else activeFirmId,
            existing = editingCandidate,
            isSaving = isSaving,
            onDismiss = { showCandidateDialog = false },
            onSave = { cand ->
                onSaveCandidate(cand)
                showCandidateDialog = false
            }
        )
    }

    pendingDeleteReq?.let { req ->
        AlertDialog(
            onDismissRequest = { pendingDeleteReq = null },
            title = { Text("Delete Requirement?") },
            text = { Text("Remove ${req.roleTrade} (${req.siteLocation})?") },
            confirmButton = {
                TextButton(onClick = { onDeleteRequisition(req.id); pendingDeleteReq = null }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteReq = null }) { Text("Cancel") } }
        )
    }

    pendingDeleteCandidate?.let { cand ->
        AlertDialog(
            onDismissRequest = { pendingDeleteCandidate = null },
            title = { Text("Remove Candidate?") },
            text = { Text("Delete ${cand.fullName} from the hiring pipeline?") },
            confirmButton = {
                TextButton(onClick = { onDeleteCandidate(cand.id); pendingDeleteCandidate = null }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteCandidate = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun EmptyHiringCard(title: String, subtitle: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Rounded.WorkOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp)
            )
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RequisitionCard(
    req: JobRequisition,
    firmShort: String,
    onEdit: () -> Unit,
    onToggleStatus: () -> Unit,
    onDelete: () -> Unit
) {
    val progress = if (req.headcountNeeded > 0) {
        (req.headcountFilled.toFloat() / req.headcountNeeded.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(req.roleTrade, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = listOfNotNull(
                            req.siteLocation.takeIf { it.isNotBlank() },
                            firmShort.takeIf { it.isNotBlank() }
                        ).joinToString(" • ").ifBlank { "Any Site" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (req.urgencyEnum == RequisitionUrgency.URGENT && req.statusEnum == RequisitionStatus.OPEN) {
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.errorContainer) {
                            Text(
                                "URGENT",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when (req.statusEnum) {
                            RequisitionStatus.OPEN -> MaterialTheme.colorScheme.primaryContainer
                            RequisitionStatus.FILLED -> MaterialTheme.colorScheme.secondaryContainer
                            RequisitionStatus.CLOSED -> MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Text(
                            req.statusEnum.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${req.headcountFilled} / ${req.headcountNeeded} filled",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                    fontWeight = FontWeight.Bold
                )
                if (req.dailyRateBudget > 0.0) {
                    Text(
                        text = "Budget: ${PayrollFormatters.formatInr(req.dailyRateBudget)}/day",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
            )
            if (req.targetDate.isNotBlank() || req.note.isNotBlank()) {
                Text(
                    text = listOfNotNull(
                        req.targetDate.takeIf { it.isNotBlank() }?.let { "Target: ${PayrollFormatters.formatReadableDate(it)}" },
                        req.note.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onEdit, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(48.dp)) {
                    Text("Edit")
                }
                OutlinedButton(onClick = onToggleStatus, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(48.dp)) {
                    Text(
                        when (req.statusEnum) {
                            RequisitionStatus.OPEN -> "Mark Filled"
                            RequisitionStatus.FILLED -> "Close"
                            RequisitionStatus.CLOSED -> "Reopen"
                        }
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete need", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun CandidateCard(
    candidate: Candidate,
    linkedNeedLabel: String,
    onStageChange: (CandidateStage) -> Unit,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit,
    onHireToCrew: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(candidate.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = listOfNotNull(
                            candidate.skillTrade.takeIf { it.isNotBlank() },
                            candidate.preferredSite.takeIf { it.isNotBlank() },
                            if (candidate.expectedDailyRate > 0.0) "${PayrollFormatters.formatInr(candidate.expectedDailyRate)}/day" else null
                        ).joinToString(" • ").ifBlank { "General Worker" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (linkedNeedLabel.isNotBlank()) {
                        Text(
                            text = "For: $linkedNeedLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (candidate.kycReady) {
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(13.dp))
                            Text("KYC Ready", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Stage chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CandidateStage.entries.forEach { stage ->
                    FilterChip(
                        selected = candidate.stageEnum == stage,
                        onClick = { if (candidate.stageEnum != stage) onStageChange(stage) },
                        label = { Text(stage.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (candidate.mobileNumber.isNotBlank()) {
                    IconButton(onClick = onCall) {
                        Icon(Icons.Rounded.Call, contentDescription = "Call candidate")
                    }
                    IconButton(onClick = onWhatsApp) {
                        Icon(Icons.Rounded.Chat, contentDescription = "WhatsApp candidate", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                if (candidate.stageEnum != CandidateStage.HIRED) {
                    Button(
                        onClick = onHireToCrew,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("hire_to_crew_button")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Hire to Crew", maxLines = 1)
                    }
                }
                TextButton(onClick = onEdit, modifier = Modifier.height(48.dp)) { Text("Edit") }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete candidate", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RequisitionDialog(
    firms: List<BusinessProfile>,
    skillLevels: List<SkillLevel>,
    defaultFirmId: String,
    existing: JobRequisition?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (JobRequisition) -> Unit
) {
    var firmId by remember { mutableStateOf(existing?.firmId?.ifBlank { defaultFirmId } ?: defaultFirmId) }
    var site by remember { mutableStateOf(existing?.siteLocation.orEmpty()) }
    var roleTrade by remember { mutableStateOf(existing?.roleTrade.orEmpty()) }
    var selectedSkillId by remember { mutableStateOf("") }
    var needed by remember { mutableStateOf((existing?.headcountNeeded ?: 5).toString()) }
    var filled by remember { mutableStateOf((existing?.headcountFilled ?: 0).toString()) }
    var budget by remember { mutableStateOf(existing?.dailyRateBudget?.takeIf { it > 0 }?.toLong()?.toString().orEmpty()) }
    var urgency by remember { mutableStateOf(existing?.urgencyEnum ?: RequisitionUrgency.NORMAL) }
    var targetDate by remember { mutableStateOf(existing?.targetDate.orEmpty()) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val scopedSkills = remember(skillLevels, firmId, site) {
        skillLevels.filter { it.matchesFirmAndSite(firmId, site) }
            .sortedByDescending { it.scopeRank(firmId, site) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Manpower Need" else "Edit Manpower Need", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    firms.forEach { firm ->
                        FilterChip(
                            selected = firmId == firm.id,
                            onClick = { firmId = firm.id },
                            label = { Text(DefaultFirms.shortLabelFor(firm)) }
                        )
                    }
                }
                if (scopedSkills.isNotEmpty()) {
                    CompactFilterDropdown(
                        label = "Skill Level (auto-fills trade & budget)",
                        selectedValue = selectedSkillId,
                        options = listOf(FilterDropdownOption("", "— Select Skill Level —")) +
                            scopedSkills.map { sk ->
                                FilterDropdownOption(
                                    sk.id,
                                    sk.name,
                                    "Actual ₹${PayrollFormatters.formatNumber(sk.actualDailyRate)}/d • Comp ₹${PayrollFormatters.formatNumber(sk.complianceDailyRate)}/d"
                                )
                            },
                        onSelect = { sid ->
                            selectedSkillId = sid
                            val sk = scopedSkills.firstOrNull { it.id == sid }
                            if (sk != null) {
                                roleTrade = sk.name
                                errorMsg = null
                                val r = sk.actualDailyRate.takeIf { it > 0.0 } ?: sk.complianceDailyRate
                                if (r > 0.0) budget = PayrollFormatters.formatNumber(r)
                            }
                        },
                        isHighlighted = selectedSkillId.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "req_skill_dropdown"
                    )
                }
                OutlinedTextField(
                    value = roleTrade,
                    onValueChange = { roleTrade = it.take(100); errorMsg = null },
                    label = { Text("Role / Trade *") },
                    placeholder = { Text("e.g. Welder, Helper, Electrician") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                val reqSites = remember(firms, firmId) {
                    DefaultSites.parseCsv(firms.firstOrNull { it.id == firmId }?.sitesCsv.orEmpty()).ifEmpty { listOf("Everest", "Birlanu") }
                }
                SiteDropdownField(
                    label = "Client Site / Plant",
                    selectedSite = site,
                    availableSites = reqSites,
                    onSiteSelected = { site = DefaultSites.canonicalSiteName(it) },
                    allowAddNew = true,
                    testTag = "req_site_dropdown"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = needed,
                        onValueChange = { needed = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("Needed") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = filled,
                        onValueChange = { filled = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("Filled") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = budget,
                    onValueChange = { budget = it.filter { c -> c.isDigit() || c == '.' }.take(8) },
                    label = { Text("Daily Rate Budget (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RequisitionUrgency.entries.forEach { u ->
                        FilterChip(
                            selected = urgency == u,
                            onClick = { urgency = u },
                            label = { Text(u.label) }
                        )
                    }
                }
                DatePickerField(label = "Target Join Date", isoDate = targetDate, onDateSelected = { targetDate = it })
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(300) },
                    label = { Text("Notes (Optional)") },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    if (roleTrade.trim().isEmpty()) {
                        errorMsg = "Please enter the role or trade."
                        return@Button
                    }
                    onSave(
                        JobRequisition(
                            id = existing?.id.orEmpty(),
                            firmId = firmId,
                            siteLocation = DefaultSites.canonicalSiteName(site),
                            roleTrade = roleTrade.trim(),
                            headcountNeeded = needed.toIntOrNull()?.coerceIn(1, 5000) ?: 1,
                            headcountFilled = filled.toIntOrNull()?.coerceIn(0, 5000) ?: 0,
                            dailyRateBudget = budget.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                            urgency = urgency.name,
                            targetDate = targetDate,
                            status = existing?.status ?: RequisitionStatus.OPEN.name,
                            note = note.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("req_dialog_save_button")
            ) { Text("Save Need") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CandidateDialog(
    firms: List<BusinessProfile>,
    requisitions: List<JobRequisition>,
    skillLevels: List<SkillLevel>,
    defaultFirmId: String,
    existing: Candidate?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (Candidate) -> Unit
) {
    var firmId by remember { mutableStateOf(existing?.firmId?.ifBlank { defaultFirmId } ?: defaultFirmId) }
    var reqId by remember { mutableStateOf(existing?.requisitionId.orEmpty()) }
    var reqMenuExpanded by remember { mutableStateOf(false) }
    var fullName by remember { mutableStateOf(existing?.fullName.orEmpty()) }
    var mobile by remember { mutableStateOf(existing?.mobileNumber.orEmpty()) }
    var skill by remember { mutableStateOf(existing?.skillTrade.orEmpty()) }
    var selectedSkillId by remember { mutableStateOf("") }
    var preferredSite by remember { mutableStateOf(existing?.preferredSite.orEmpty()) }
    var expectedRate by remember { mutableStateOf(existing?.expectedDailyRate?.takeIf { it > 0 }?.toLong()?.toString().orEmpty()) }
    var kycReady by remember { mutableStateOf(existing?.kycReady ?: false) }
    var stage by remember { mutableStateOf(existing?.stageEnum ?: CandidateStage.NEW) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedReq = requisitions.firstOrNull { it.id == reqId }
    val scopedSkills = remember(skillLevels, firmId, preferredSite) {
        skillLevels.filter { it.matchesFirmAndSite(firmId, preferredSite) }
            .sortedByDescending { it.scopeRank(firmId, preferredSite) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Candidate" else "Edit Candidate", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    firms.forEach { firm ->
                        FilterChip(
                            selected = firmId == firm.id,
                            onClick = { firmId = firm.id },
                            label = { Text(DefaultFirms.shortLabelFor(firm)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it.take(100); errorMsg = null },
                    label = { Text("Candidate Name *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it.filter { c -> c.isDigit() }.take(10) },
                    label = { Text("Mobile Number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (scopedSkills.isNotEmpty()) {
                    CompactFilterDropdown(
                        label = "Skill Level (auto-fills trade & rate)",
                        selectedValue = selectedSkillId,
                        options = listOf(FilterDropdownOption("", "— Select Skill Level —")) +
                            scopedSkills.map { sk ->
                                FilterDropdownOption(
                                    sk.id,
                                    sk.name,
                                    "Actual ₹${PayrollFormatters.formatNumber(sk.actualDailyRate)}/d • Comp ₹${PayrollFormatters.formatNumber(sk.complianceDailyRate)}/d"
                                )
                            },
                        onSelect = { sid ->
                            selectedSkillId = sid
                            val sk = scopedSkills.firstOrNull { it.id == sid }
                            if (sk != null) {
                                skill = sk.name
                                val r = sk.actualDailyRate.takeIf { it > 0.0 } ?: sk.complianceDailyRate
                                if (r > 0.0) expectedRate = PayrollFormatters.formatNumber(r)
                            }
                        },
                        isHighlighted = selectedSkillId.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "cand_skill_dropdown"
                    )
                }
                OutlinedTextField(
                    value = skill,
                    onValueChange = { skill = it.take(80) },
                    label = { Text("Skill / Trade") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                val candSites = remember(firms, firmId) {
                    DefaultSites.parseCsv(firms.firstOrNull { it.id == firmId }?.sitesCsv.orEmpty()).ifEmpty { listOf("Everest", "Birlanu") }
                }
                SiteDropdownField(
                    label = "Preferred Site",
                    selectedSite = preferredSite,
                    availableSites = candSites,
                    onSiteSelected = { preferredSite = DefaultSites.canonicalSiteName(it) },
                    allowAddNew = true,
                    testTag = "cand_site_dropdown"
                )
                OutlinedTextField(
                    value = expectedRate,
                    onValueChange = { expectedRate = it.filter { c -> c.isDigit() || c == '.' }.take(8) },
                    label = { Text("Rate ₹/day") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (requisitions.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = reqMenuExpanded,
                        onExpandedChange = { reqMenuExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedReq?.let { "${it.roleTrade} • ${it.siteLocation}" } ?: "No linked requirement",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Link to Open Need") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = reqMenuExpanded) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = reqMenuExpanded,
                            onDismissRequest = { reqMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("None") },
                                onClick = { reqId = ""; reqMenuExpanded = false }
                            )
                            requisitions.forEach { r ->
                                DropdownMenuItem(
                                    text = { Text("${r.roleTrade} • ${r.siteLocation} (${r.remainingCount} open)") },
                                    onClick = {
                                        reqId = r.id
                                        if (skill.isBlank()) skill = r.roleTrade
                                        if (preferredSite.isBlank()) preferredSite = r.siteLocation
                                        reqMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = kycReady, onCheckedChange = { kycReady = it })
                    Text("KYC Ready (Aadhaar / Bank available)", style = MaterialTheme.typography.bodySmall)
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(300) },
                    label = { Text("Notes (Optional)") },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    if (fullName.trim().isEmpty()) {
                        errorMsg = "Please enter the candidate name."
                        return@Button
                    }
                    onSave(
                        Candidate(
                            id = existing?.id.orEmpty(),
                            firmId = firmId,
                            requisitionId = reqId,
                            fullName = fullName.trim(),
                            mobileNumber = mobile.trim(),
                            skillTrade = skill.trim(),
                            preferredSite = DefaultSites.canonicalSiteName(preferredSite),
                            expectedDailyRate = expectedRate.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                            kycReady = kycReady,
                            stage = stage.name,
                            hiredEmployeeId = existing?.hiredEmployeeId.orEmpty(),
                            note = note.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("cand_dialog_save_button")
            ) { Text("Save Candidate") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
