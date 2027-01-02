package com.example.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MenuAnchorType
import com.example.data.model.BusinessProfile
import com.example.data.model.ComplianceWageBreakup
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.EmploymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.SkillLevel
import com.example.ui.components.CompactFilterDropdown
import com.example.ui.components.ComplianceBreakupDraft
import com.example.ui.components.ComplianceBreakupEditorSection
import com.example.ui.components.ComplianceRateMismatchConfirmDialog
import com.example.ui.components.CrewBookSearchField
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FilterDropdownOption
import com.example.ui.components.matchesEmployeeQuery
import com.example.ui.theme.JetBrainsMono
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillLevelsScreen(
    skillLevels: List<SkillLevel>,
    employees: List<Employee>,
    empCompBreakups: Map<String, ComplianceWageBreakup> = emptyMap(),
    customComponents: List<com.example.data.model.CustomWageComponent> = emptyList(),
    firms: List<BusinessProfile> = DefaultFirms.list,
    initialFirmId: String = DefaultFirms.ALL_FIRMS_ID,
    initialSite: String = DefaultSites.ALL_SITES,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSaveSkill: (
        skill: SkillLevel,
        syncAssignedWorkers: Boolean,
        applyActualRates: Boolean,
        applyComplianceRates: Boolean,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteSkill: (SkillLevel) -> Unit,
    onSeedDefaults: (firmId: String, siteLocation: String) -> Unit,
    onAssignSkillToEmployees: (
        employeeIds: List<String>,
        skill: SkillLevel,
        applyActualRates: Boolean,
        applyComplianceRates: Boolean,
        onDone: () -> Unit
    ) -> Unit,
    onAddSiteToFirm: (firmId: String, siteName: String) -> Unit = { _, _ -> }
) {
    var editingSkill by remember { mutableStateOf<SkillLevel?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showCopyDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<SkillLevel?>(null) }
    var assignTargetSkill by remember { mutableStateOf<SkillLevel?>(null) }

    val availableFirms = remember(firms) { firms.ifEmpty { DefaultFirms.list } }
    val resolvedInitialFirmId = remember(initialFirmId, availableFirms) {
        if (initialFirmId.isNotBlank() && initialFirmId != DefaultFirms.ALL_FIRMS_ID &&
            availableFirms.any { it.id == initialFirmId }
        ) initialFirmId
        else availableFirms.first().id
    }
    var filterFirmId by rememberSaveable { mutableStateOf(resolvedInitialFirmId) }
    if (availableFirms.none { it.id == filterFirmId }) {
        filterFirmId = availableFirms.first().id
    }

    val filterSites = remember(filterFirmId, availableFirms, employees) {
        val f = availableFirms.firstOrNull { it.id == filterFirmId } ?: availableFirms.first()
        DefaultSites.sitesForFirm(f, employees).distinctBy { it.lowercase() }.sorted()
    }
    val resolvedInitialSite = remember(initialSite, filterSites) {
        val clean = initialSite.takeIf { it.isNotBlank() && !it.equals(DefaultSites.ALL_SITES, true) }
            ?.let { DefaultSites.canonicalSiteName(it) }
        when {
            clean != null && filterSites.any { it.equals(clean, ignoreCase = true) } ->
                filterSites.first { it.equals(clean, ignoreCase = true) }
            clean != null -> clean
            filterSites.isNotEmpty() -> filterSites.first()
            else -> ""
        }
    }
    var filterSite by rememberSaveable { mutableStateOf(resolvedInitialSite) }
    if (filterSites.isNotEmpty() && (filterSite.isBlank() || filterSites.none { it.equals(filterSite, ignoreCase = true) })) {
        filterSite = filterSites.first()
    }

    val viewingSpecificSite = filterSite.isNotBlank() && !filterSite.equals(DefaultSites.ALL_SITES, true)
    val inFirmScope: (SkillLevel) -> Boolean = { sk ->
        sk.isFirmSpecific && sk.firmId == filterFirmId
    }
    val siteOwnedSkills = remember(skillLevels, filterFirmId, filterSite) {
        if (viewingSpecificSite) {
            skillLevels.filter { sk ->
                inFirmScope(sk) && sk.isSiteSpecific &&
                    DefaultSites.canonicalSiteName(sk.siteLocation).equals(DefaultSites.canonicalSiteName(filterSite), ignoreCase = true)
            }
        } else {
            emptyList()
        }
    }
    val inheritedDefaults = remember(skillLevels, filterFirmId, filterSite, siteOwnedSkills) {
        if (!viewingSpecificSite) emptyList()
        else skillLevels.filter { sk ->
            (!sk.isFirmSpecific || !sk.isSiteSpecific) &&
                (!sk.isFirmSpecific || sk.firmId == filterFirmId) &&
                siteOwnedSkills.none { owned -> owned.name.trim().equals(sk.name.trim(), ignoreCase = true) }
        }
    }
    val visibleSkills = siteOwnedSkills

    val activeEmployees = remember(employees) {
        employees.filter { it.statusEnum != EmploymentStatus.INACTIVE }
    }
    val countsBySkillId = remember(activeEmployees) {
        activeEmployees.filter { it.skillLevelId.isNotBlank() }.groupingBy { it.skillLevelId }.eachCount()
    }
    val scopedEmployees = remember(activeEmployees, filterFirmId, filterSite) {
        activeEmployees.filter { emp ->
            val fOk = emp.firmId == filterFirmId
            val sOk = !viewingSpecificSite ||
                DefaultSites.canonicalSiteName(emp.siteLocation).equals(DefaultSites.canonicalSiteName(filterSite), ignoreCase = true)
            fOk && sOk
        }
    }
    val assignedTotal = scopedEmployees.count { it.skillLevelId.isNotBlank() }
    val unassignedCount = (scopedEmployees.size - assignedTotal).coerceAtLeast(0)
    val seedFirmId = filterFirmId
    val seedSite = if (viewingSpecificSite) filterSite else filterSites.firstOrNull().orEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Skill Levels & Rates", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("skill_levels_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showCopyDialog = true },
                        enabled = !isSaving,
                        modifier = Modifier.testTag("skill_levels_copy_card_button")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Rate Card")
                    }
                    TextButton(
                        onClick = { onSeedDefaults(seedFirmId, seedSite) },
                        enabled = !isSaving,
                        modifier = Modifier.testTag("skill_levels_seed_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Presets", maxLines = 1)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Add Skill") },
                modifier = Modifier.testTag("add_skill_level_fab")
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Separate Rate Cards per Firm & Site",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Assign each skill tier to a specific Firm (and optional Site). Selecting a skill during registration, bulk assignment, or Excel import auto-fills the right rates.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                Text(
                                    text = "${visibleSkills.size} tiers shown",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMono,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "$assignedTotal assigned",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "$unassignedCount unassigned",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                                )
                            }
                        }
                    }
                }

                // Firm & Site Filter Bar (Clean Dropdown Menus)
                item {
                    val firmOptions = remember(availableFirms) {
                        availableFirms.map { f ->
                            FilterDropdownOption(
                                value = f.id,
                                label = f.shortCode.ifBlank { f.companyName.take(16) },
                                subtitle = f.companyName
                            )
                        }
                    }
                    val siteOptions = remember(filterSites) {
                        filterSites.map { s -> FilterDropdownOption(s, s) }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CompactFilterDropdown(
                            label = "Firm",
                            selectedValue = filterFirmId,
                            options = firmOptions,
                            onSelect = { nextFirmId ->
                                filterFirmId = nextFirmId
                                val f = availableFirms.firstOrNull { it.id == nextFirmId }
                                val nextSites = if (f != null) DefaultSites.sitesForFirm(f, employees) else emptyList()
                                filterSite = nextSites.firstOrNull { it.equals(filterSite, true) }
                                    ?: nextSites.firstOrNull().orEmpty()
                            },
                            isHighlighted = true,
                            modifier = Modifier.weight(1f),
                            testTag = "skill_filter_firm_dropdown"
                        )
                        CompactFilterDropdown(
                            label = "Site",
                            selectedValue = filterSite.ifBlank { "Add Site" },
                            options = siteOptions.ifEmpty { listOf(FilterDropdownOption("", "No sites yet")) },
                            onSelect = { if (it.isNotBlank()) filterSite = it },
                            isHighlighted = viewingSpecificSite,
                            modifier = Modifier.weight(1f),
                            testTag = "skill_filter_site_dropdown"
                        )
                    }
                }

                // Horizontal Per-Site Rate Card Tab Strip (Distinct Card Per Firm & Site)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filterSites.forEach { sName ->
                            val siteCount = remember(skillLevels, filterFirmId, sName) {
                                skillLevels.count { sk ->
                                    inFirmScope(sk) && sk.isSiteSpecific &&
                                        DefaultSites.canonicalSiteName(sk.siteLocation).equals(DefaultSites.canonicalSiteName(sName), ignoreCase = true)
                                }
                            }
                            FilterChip(
                                selected = viewingSpecificSite && filterSite.equals(sName, ignoreCase = true),
                                onClick = { filterSite = sName },
                                label = { Text("$sName ($siteCount)", maxLines = 1) },
                                modifier = Modifier.testTag("skill_tab_${sName.lowercase().replace(Regex("[^a-z0-9]+"), "_")}")
                            )
                        }
                    }
                }

                if (viewingSpecificSite) {
                    item {
                        Text(
                            text = "${filterSite.uppercase()} CUSTOM RATE CARD (${siteOwnedSkills.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                        )
                    }
                }

                if (siteOwnedSkills.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WorkspacePremium,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = if (viewingSpecificSite) "No Rate Card for $filterSite Yet" else "Select or Add a Site",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (viewingSpecificSite) {
                                        "Each firm and site owns a distinct skill rate card. Load starter presets, copy a card from another site, or tap Add Skill."
                                    } else {
                                        "Tap Add Skill to create a site-specific skill tier."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (viewingSpecificSite) {
                                        OutlinedButton(
                                            onClick = { showCopyDialog = true },
                                            enabled = !isSaving,
                                            modifier = Modifier.testTag("skill_levels_copy_empty_button")
                                        ) {
                                            Text("Copy Site")
                                        }
                                    }
                                    Button(
                                        onClick = { onSeedDefaults(seedFirmId, seedSite) },
                                        enabled = !isSaving,
                                        modifier = Modifier.testTag("skill_levels_seed_empty_button")
                                    ) {
                                        Text("Load Defaults")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(siteOwnedSkills, key = { it.id }) { skill ->
                        val assignedCrew = activeEmployees.filter { emp ->
                            emp.skillLevelId == skill.id &&
                                (!skill.isFirmSpecific || emp.firmId == skill.firmId) &&
                                (!skill.isSiteSpecific || DefaultSites.canonicalSiteName(emp.siteLocation).equals(DefaultSites.canonicalSiteName(skill.siteLocation), ignoreCase = true))
                        }
                        val outOfSyncIds = assignedCrew
                            .filter { emp -> skill.isWorkerOutOfSync(emp, empCompBreakups[emp.id]) }
                            .map { it.id }
                        SkillLevelCard(
                            skill = skill,
                            scopeLabel = skill.scopeBadge(availableFirms),
                            assignedCount = assignedCrew.size,
                            outOfSyncCount = outOfSyncIds.size,
                            isSaving = isSaving,
                            onEdit = { editingSkill = skill },
                            onAssignCrew = { assignTargetSkill = skill },
                            onSyncAssigned = {
                                if (outOfSyncIds.isNotEmpty()) {
                                    onAssignSkillToEmployees(outOfSyncIds, skill, true, true) {}
                                }
                            },
                            onDelete = { deleteTarget = skill }
                        )
                    }
                }

                if (viewingSpecificSite && inheritedDefaults.isNotEmpty()) {
                    item {
                        Text(
                            text = "LEGACY UNASSIGNED TIERS (${inheritedDefaults.size}) • TAP ASSIGN TO ISOLATE FOR $filterSite",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp, start = 2.dp)
                        )
                    }
                    items(inheritedDefaults, key = { "inh_${it.id}" }) { shared ->
                        val targetFirm = if (filterFirmId == DefaultFirms.ALL_FIRMS_ID) {
                            shared.firmId.ifBlank { availableFirms.first().id }
                        } else filterFirmId
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(shared.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "Actual ${if (shared.actualDailyRate > 0) "₹${PayrollFormatters.formatNumber(shared.actualDailyRate)}/d" else "—"} • Comp ${if (shared.complianceDailyRate > 0) "₹${PayrollFormatters.formatNumber(shared.complianceDailyRate)}/d" else "—"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = JetBrainsMono,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        val slug = listOf(targetFirm, filterSite, shared.name)
                                            .map { it.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_') }
                                            .filter { it.isNotBlank() }
                                            .joinToString("_")
                                        val cloned = shared.copy(
                                            id = slug,
                                            firmId = targetFirm,
                                            siteLocation = DefaultSites.canonicalSiteName(filterSite)
                                        )
                                        onSaveSkill(cloned, false, false, false) {
                                            editingSkill = cloned
                                        }
                                    },
                                    enabled = !isSaving,
                                    modifier = Modifier.testTag("customize_skill_${shared.id}")
                                ) {
                                    Text("Customize", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCopyDialog) {
        CopyRateCardDialog(
            firms = availableFirms,
            employees = employees,
            skillLevels = skillLevels,
            defaultTargetFirmId = if (filterFirmId == DefaultFirms.ALL_FIRMS_ID) availableFirms.first().id else filterFirmId,
            defaultTargetSite = if (viewingSpecificSite) filterSite else "",
            onDismiss = { showCopyDialog = false },
            onConfirmCopy = { clonedList, dstFirm, dstSite ->
                clonedList.forEach { sk ->
                    onSaveSkill(sk, false, false, false) {}
                }
                filterFirmId = dstFirm
                filterSite = dstSite
                showCopyDialog = false
            }
        )
    }

    if (showCreateDialog || editingSkill != null) {
        val current = editingSkill
        val assignedCount = current?.let { countsBySkillId[it.id] ?: 0 } ?: 0
        SkillLevelEditDialog(
            existing = current,
            firms = availableFirms,
            employees = employees,
            defaultFirmId = filterFirmId,
            defaultSite = if (viewingSpecificSite) filterSite else filterSites.firstOrNull().orEmpty(),
            nextSortOrder = (skillLevels.maxOfOrNull { it.sortOrder } ?: 0) + 1,
            assignedCount = assignedCount,
            customComponents = customComponents,
            isSaving = isSaving,
            onAddSiteToFirm = onAddSiteToFirm,
            onDismiss = {
                if (!isSaving) {
                    showCreateDialog = false
                    editingSkill = null
                }
            },
            onSave = { updated, syncWorkers, applyActual, applyComp ->
                if (updated.firmId.isNotBlank()) filterFirmId = updated.firmId
                if (updated.siteLocation.isNotBlank()) filterSite = DefaultSites.canonicalSiteName(updated.siteLocation)
                onSaveSkill(updated, syncWorkers, applyActual, applyComp) {
                    showCreateDialog = false
                    editingSkill = null
                }
            }
        )
    }

    assignTargetSkill?.let { skill ->
        val matchingEmployees = activeEmployees.filter { emp ->
            (!skill.isFirmSpecific || emp.firmId == skill.firmId) &&
                (!skill.isSiteSpecific || DefaultSites.canonicalSiteName(emp.siteLocation).equals(DefaultSites.canonicalSiteName(skill.siteLocation), ignoreCase = true))
        }
        AssignWorkersToSkillDialog(
            skill = skill,
            scopeLabel = skill.scopeBadge(availableFirms),
            employees = matchingEmployees,
            isSaving = isSaving,
            onDismiss = { if (!isSaving) assignTargetSkill = null },
            onConfirm = { ids, applyActual, applyComp ->
                onAssignSkillToEmployees(ids, skill, applyActual, applyComp) {
                    assignTargetSkill = null
                }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!isSaving) deleteTarget = null },
            title = { Text("Delete \"${target.name}\"?") },
            text = {
                Text("This removes the skill tier from the rate card list. Existing workers will keep their saved daily and OT rates.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSkill(target)
                        deleteTarget = null
                    },
                    enabled = !isSaving
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }, enabled = !isSaving) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SkillLevelCard(
    skill: SkillLevel,
    scopeLabel: String,
    assignedCount: Int,
    outOfSyncCount: Int,
    isSaving: Boolean,
    onEdit: () -> Unit,
    onAssignCrew: () -> Unit,
    onSyncAssigned: () -> Unit,
    onDelete: () -> Unit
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = skill.badgeLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = JetBrainsMono,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = skill.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = scopeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (skill.isFirmSpecific) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (skill.notes.isNotBlank()) {
                        Text(
                            text = skill.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "$assignedCount crew",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                RateBox(
                    label = "ACTUAL (Direct Payout)",
                    daily = skill.actualDailyRate,
                    otHourly = skill.actualOtHourlyRate,
                    container = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    accent = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f)
                )
                RateBox(
                    label = "COMPLIANCE (PF / ESIC)",
                    daily = skill.complianceDailyRate,
                    otHourly = skill.complianceOtHourlyRate,
                    container = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                    accent = MaterialTheme.colorScheme.onTertiaryContainer,
                    breakupSummary = if (skill.complianceBreakup.isConfigured) {
                        val b = skill.complianceBreakup
                        buildList {
                            if (b.basic > 0) add("B:${PayrollFormatters.formatNumber(b.basic)}")
                            if (b.da > 0) add("DA:${PayrollFormatters.formatNumber(b.da)}")
                            if (b.hra > 0) add("HRA:${PayrollFormatters.formatNumber(b.hra)}")
                            val others = listOf(b.teaCanteen, b.conveyance, b.washing, b.leaveWithWages).count { it > 0 }
                            if (others > 0) add("+$others more")
                        }.joinToString(" ")
                    } else null,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onAssignCrew,
                    enabled = !isSaving,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Assign Crew", maxLines = 1)
                }
                if (assignedCount > 0) {
                    if (outOfSyncCount == 0) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.testTag("skill_synced_badge_${skill.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "All assigned workers are synced",
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Synced",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = onSyncAssigned,
                            enabled = !isSaving,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("skill_sync_button_${skill.id}")
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sync $outOfSyncCount", maxLines = 1)
                        }
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onEdit, enabled = !isSaving) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit ${skill.name}")
                }
                IconButton(onClick = onDelete, enabled = !isSaving) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${skill.name}", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun RateBox(
    label: String,
    daily: Double,
    otHourly: Double,
    container: androidx.compose.ui.graphics.Color,
    accent: androidx.compose.ui.graphics.Color,
    breakupSummary: String? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = container,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accent.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (daily > 0) "${PayrollFormatters.formatInr(daily)}/day" else "Rate not set",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = JetBrainsMono,
                color = accent
            )
            Text(
                text = if (otHourly > 0) "OT ${PayrollFormatters.formatInr(otHourly, showDecimals = true)}/hr" else "OT: —",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMono,
                color = accent.copy(alpha = 0.85f)
            )
            if (!breakupSummary.isNullOrBlank()) {
                Text(
                    text = breakupSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SkillLevelEditDialog(
    existing: SkillLevel?,
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    defaultFirmId: String,
    defaultSite: String,
    nextSortOrder: Int,
    assignedCount: Int,
    customComponents: List<com.example.data.model.CustomWageComponent> = emptyList(),
    isSaving: Boolean,
    onAddSiteToFirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (SkillLevel, Boolean, Boolean, Boolean) -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var shortCode by remember(existing) { mutableStateOf(existing?.shortCode.orEmpty()) }
    var selectedFirmId by remember(existing, defaultFirmId) {
        mutableStateOf(
            existing?.firmId?.takeIf { it.isNotBlank() && it != DefaultFirms.ALL_FIRMS_ID }
                ?: defaultFirmId.takeIf { it.isNotBlank() && it != DefaultFirms.ALL_FIRMS_ID }
                ?: firms.first().id
        )
    }
    var selectedSite by remember(existing, defaultSite) {
        mutableStateOf(
            existing?.siteLocation?.takeIf { it.isNotBlank() && !it.equals(DefaultSites.ALL_SITES, true) }
                ?.let { DefaultSites.canonicalSiteName(it) }
                ?: defaultSite.takeIf { it.isNotBlank() && !it.equals(DefaultSites.ALL_SITES, true) }
                    ?.let { DefaultSites.canonicalSiteName(it) }.orEmpty()
        )
    }
    var firmExpanded by remember { mutableStateOf(false) }
    var siteExpanded by remember { mutableStateOf(false) }
    var showAddSiteField by remember { mutableStateOf(false) }
    var newSiteInput by remember { mutableStateOf("") }

    var actualDaily by remember(existing) {
        mutableStateOf(existing?.actualDailyRate?.takeIf { it > 0 }?.let { PayrollFormatters.formatNumber(it) }.orEmpty())
    }
    var actualOt by remember(existing) {
        mutableStateOf(existing?.actualOtHourlyRate?.takeIf { it > 0 }?.let { PayrollFormatters.formatNumber(it) }.orEmpty())
    }
    var compDaily by remember(existing) {
        mutableStateOf(existing?.complianceDailyRate?.takeIf { it > 0 }?.let { PayrollFormatters.formatNumber(it) }.orEmpty())
    }
    var compOt by remember(existing) {
        mutableStateOf(existing?.complianceOtHourlyRate?.takeIf { it > 0 }?.let { PayrollFormatters.formatNumber(it) }.orEmpty())
    }
    var breakupDraft by remember(existing) {
        mutableStateOf(ComplianceBreakupDraft.fromBreakup(existing?.complianceBreakup ?: ComplianceWageBreakup()))
    }
    var showMismatchConfirm by remember { mutableStateOf(false) }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }
    var applyActual by remember { mutableStateOf(true) }
    var applyComp by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    val previousCompRate = existing?.complianceDailyRate?.takeIf { it > 0.0 } ?: compDaily.toDoubleOrNull() ?: 0.0

    val selectedFirm = firms.firstOrNull { it.id == selectedFirmId }
    val firmSites = remember(selectedFirm, employees) {
        if (selectedFirm != null) DefaultSites.sitesForFirm(selectedFirm, employees)
        else firms.flatMap { DefaultSites.sitesForFirm(it, employees) }.distinctBy { it.lowercase() }.sorted()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Skill Level" else "Edit Skill Level") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(60); error = null },
                        label = { Text("Skill Name *") },
                        placeholder = { Text("e.g. Skilled, Welder") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.weight(1.6f)
                    )
                    OutlinedTextField(
                        value = shortCode,
                        onValueChange = { shortCode = it.uppercase().take(6) },
                        label = { Text("Code") },
                        placeholder = { Text("SK") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.weight(0.8f)
                    )
                }

                // Firm Selector
                ExposedDropdownMenuBox(
                    expanded = firmExpanded,
                    onExpandedChange = { firmExpanded = !firmExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedFirm?.companyName ?: firms.first().companyName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Firm *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = firmExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .testTag("skill_dialog_firm_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = firmExpanded,
                        onDismissRequest = { firmExpanded = false }
                    ) {
                        firms.forEach { firm ->
                            DropdownMenuItem(
                                text = { Text(firm.companyName) },
                                onClick = {
                                    selectedFirmId = firm.id
                                    val validSites = DefaultSites.sitesForFirm(firm, employees)
                                    if (selectedSite.isNotBlank() && validSites.none { it.equals(selectedSite, true) }) {
                                        selectedSite = validSites.firstOrNull().orEmpty()
                                    }
                                    firmExpanded = false
                                }
                            )
                        }
                    }
                }

                // Site Selector (Distinct Rate Card Per Site)
                ExposedDropdownMenuBox(
                    expanded = siteExpanded,
                    onExpandedChange = { siteExpanded = !siteExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedSite.ifBlank { firmSites.firstOrNull() ?: "Tap to Add Site" },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Site *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = siteExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .testTag("skill_dialog_site_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = siteExpanded,
                        onDismissRequest = { siteExpanded = false }
                    ) {
                        firmSites.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(s) },
                                onClick = {
                                    selectedSite = DefaultSites.canonicalSiteName(s)
                                    siteExpanded = false
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("+ Add New Site…", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) },
                            onClick = {
                                siteExpanded = false
                                showAddSiteField = true
                            }
                        )
                    }
                }
                if (showAddSiteField) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newSiteInput,
                            onValueChange = { newSiteInput = it.take(60) },
                            label = { Text("New Site Name") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val clean = DefaultSites.canonicalSiteName(newSiteInput)
                                if (clean.isNotBlank()) {
                                    selectedSite = clean
                                    if (selectedFirmId.isNotBlank()) onAddSiteToFirm(selectedFirmId, clean)
                                    newSiteInput = ""
                                    showAddSiteField = false
                                }
                            },
                            modifier = Modifier.height(48.dp)
                        ) { Text("Add") }
                    }
                }

                Text("Actual Labour Payment Rate", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = actualDaily,
                        onValueChange = { actualDaily = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Daily (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = actualOt,
                        onValueChange = { actualOt = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("OT / Hr (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Compliance Salary Sheet Rate", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = compDaily,
                        onValueChange = { compDaily = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Daily (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = compOt,
                        onValueChange = { compOt = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("OT / Hr (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                ComplianceBreakupEditorSection(
                    draft = breakupDraft,
                    onDraftChange = { next ->
                        breakupDraft = next
                        val nextTot = next.total
                        if (nextTot > 0.0) {
                            compDaily = PayrollFormatters.formatNumber(nextTot)
                        }
                    },
                    previouslyAssignedDailyRate = previousCompRate,
                    customComponents = customComponents
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(250) },
                    label = { Text("Trades / Notes (Optional)") },
                    placeholder = { Text("Fitter, Mason, Helper...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (existing != null && assignedCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth().testTag("skill_auto_sync_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Auto-Sync Rates",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Saving automatically overwrites Actual & Compliance rates for matching assigned workers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isEmpty()) {
                        error = "Enter a skill level name"
                        return@Button
                    }
                    val breakup = breakupDraft.toBreakup()
                    val breakupTotal = breakup.total
                    val compareBase = existing?.complianceDailyRate?.takeIf { it > 0.0 } ?: 0.0
                    if (compareBase > 0.0 && breakupTotal > 0.0 && abs(breakupTotal - compareBase) > 0.01) {
                        showMismatchConfirm = true
                        return@Button
                    }
                    val finalCompDaily = if (breakupTotal > 0.0) breakupTotal else (compDaily.toDoubleOrNull() ?: 0.0)
                    onSave(
                        SkillLevel(
                            id = existing?.id.orEmpty(),
                            userId = existing?.userId.orEmpty(),
                            firmId = selectedFirmId.trim(),
                            siteLocation = selectedSite.trim().takeIf { it.isNotEmpty() }?.let { DefaultSites.canonicalSiteName(it) }.orEmpty(),
                            name = cleanName,
                            shortCode = shortCode.trim().uppercase(),
                            actualDailyRate = actualDaily.toDoubleOrNull() ?: 0.0,
                            actualOtHourlyRate = actualOt.toDoubleOrNull() ?: 0.0,
                            complianceDailyRate = finalCompDaily,
                            complianceOtHourlyRate = compOt.toDoubleOrNull() ?: 0.0,
                            sortOrder = existing?.sortOrder ?: nextSortOrder,
                            notes = notes.trim(),
                            complianceBreakup = breakup
                        ),
                        existing != null && assignedCount > 0,
                        applyActual,
                        applyComp
                    )
                },
                enabled = !isSaving
            ) {
                Text(if (isSaving) "Saving…" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") }
        }
    )

    if (showMismatchConfirm) {
        val breakup = breakupDraft.toBreakup()
        ComplianceRateMismatchConfirmDialog(
            title = "Confirm Compliance Rate Change",
            previousRate = existing?.complianceDailyRate ?: 0.0,
            newBreakupTotal = breakup.total,
            extraNote = if (assignedCount > 0) {
                "Saving will overwrite the Compliance daily rate and breakup for $assignedCount assigned worker(s)."
            } else null,
            onDismiss = { showMismatchConfirm = false },
            onConfirm = {
                showMismatchConfirm = false
                onSave(
                    SkillLevel(
                        id = existing?.id.orEmpty(),
                        userId = existing?.userId.orEmpty(),
                        firmId = selectedFirmId.trim(),
                        siteLocation = selectedSite.trim().takeIf { it.isNotEmpty() }?.let { DefaultSites.canonicalSiteName(it) }.orEmpty(),
                        name = name.trim(),
                        shortCode = shortCode.trim().uppercase(),
                        actualDailyRate = actualDaily.toDoubleOrNull() ?: 0.0,
                        actualOtHourlyRate = actualOt.toDoubleOrNull() ?: 0.0,
                        complianceDailyRate = breakup.total,
                        complianceOtHourlyRate = compOt.toDoubleOrNull() ?: 0.0,
                        sortOrder = existing?.sortOrder ?: nextSortOrder,
                        notes = notes.trim(),
                        complianceBreakup = breakup
                    ),
                    existing != null && assignedCount > 0,
                    applyActual,
                    applyComp
                )
            }
        )
    }
}

@Composable
private fun AssignWorkersToSkillDialog(
    skill: SkillLevel,
    scopeLabel: String,
    employees: List<Employee>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (List<String>, Boolean, Boolean) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selected by remember(skill.id) {
        mutableStateOf(employees.filter { it.skillLevelId == skill.id }.map { it.id }.toSet())
    }
    var applyActual by remember { mutableStateOf(true) }
    var applyComp by remember { mutableStateOf(true) }

    val visible = remember(employees, query) {
        val list = if (query.isBlank()) employees else employees.filter { matchesEmployeeQuery(it, query) }
        list.sortedBy { it.fullName.lowercase() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Assign Crew to ${skill.name}")
                Text(scopeLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CrewBookSearchField(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = "Search name, code, site, trade...",
                    testTag = "assign_skill_search"
                )
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${selected.size} selected",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row {
                        TextButton(onClick = { selected = selected + visible.map { it.id } }) { Text("Select All") }
                        TextButton(onClick = { selected = emptySet() }) { Text("Clear") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { applyActual = !applyActual }
                    ) {
                        Checkbox(checked = applyActual, onCheckedChange = { applyActual = it })
                        Text("Actual Rates", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { applyComp = !applyComp }
                    ) {
                        Checkbox(checked = applyComp, onCheckedChange = { applyComp = it })
                        Text("Compliance Rates", style = MaterialTheme.typography.bodySmall)
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                ) {
                    items(visible, key = { it.id }) { emp ->
                        val isChecked = emp.id in selected
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (isChecked) selected - emp.id else selected + emp.id
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { chk ->
                                    selected = if (chk) selected + emp.id else selected - emp.id
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = emp.fullName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = listOf(emp.empCode, emp.siteLocation, emp.skillLevelName.ifBlank { "No skill" })
                                        .filter { it.isNotBlank() }.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selected.toList(), applyActual, applyComp) },
                enabled = selected.isNotEmpty() && !isSaving
            ) {
                Text(if (isSaving) "Applying…" else "Apply to ${selected.size}")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") }
        }
    )
}
