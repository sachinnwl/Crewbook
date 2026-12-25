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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Employee
import com.example.data.model.EmploymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.SkillLevel
import com.example.ui.components.CrewBookSearchField
import com.example.ui.components.EmptyStateView
import com.example.ui.components.matchesEmployeeQuery
import com.example.ui.theme.JetBrainsMono

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillLevelsScreen(
    skillLevels: List<SkillLevel>,
    employees: List<Employee>,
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
    onSeedDefaults: () -> Unit,
    onAssignSkillToEmployees: (
        employeeIds: List<String>,
        skill: SkillLevel,
        applyActualRates: Boolean,
        applyComplianceRates: Boolean,
        onDone: () -> Unit
    ) -> Unit
) {
    var editingSkill by remember { mutableStateOf<SkillLevel?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<SkillLevel?>(null) }
    var assignTargetSkill by remember { mutableStateOf<SkillLevel?>(null) }

    val activeEmployees = remember(employees) {
        employees.filter { it.statusEnum != EmploymentStatus.INACTIVE }
    }
    val countsBySkillId = remember(activeEmployees) {
        activeEmployees.filter { it.skillLevelId.isNotBlank() }.groupingBy { it.skillLevelId }.eachCount()
    }
    val assignedTotal = countsBySkillId.values.sum()
    val unassignedCount = (activeEmployees.size - assignedTotal).coerceAtLeast(0)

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
                    TextButton(
                        onClick = onSeedDefaults,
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
                                text = "One Rate Card per Skill Tier",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Set separate Actual & Compliance Daily/OT rates once. Selecting a skill during registration, multi-select Crew assignment, or Excel import fills rates automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                Text(
                                    text = "${skillLevels.size} skill tiers",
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

                if (skillLevels.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WorkspacePremium,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = "No Skill Levels Yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Load standard tiers (Unskilled, Semi-Skilled, Skilled, Highly Skilled) or create your own trades with separate Actual & Compliance rates.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = onSeedDefaults,
                                    enabled = !isSaving,
                                    modifier = Modifier.testTag("skill_levels_seed_empty_button")
                                ) {
                                    Text("Load Default Tiers")
                                }
                            }
                        }
                    }
                } else {
                    items(skillLevels, key = { it.id }) { skill ->
                        val assignedCount = countsBySkillId[skill.id] ?: 0
                        SkillLevelCard(
                            skill = skill,
                            assignedCount = assignedCount,
                            isSaving = isSaving,
                            onEdit = { editingSkill = skill },
                            onAssignCrew = { assignTargetSkill = skill },
                            onSyncAssigned = {
                                val ids = activeEmployees.filter { it.skillLevelId == skill.id }.map { it.id }
                                if (ids.isNotEmpty()) {
                                    onAssignSkillToEmployees(ids, skill, true, true) {}
                                }
                            },
                            onDelete = { deleteTarget = skill }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingSkill != null) {
        val current = editingSkill
        val assignedCount = current?.let { countsBySkillId[it.id] ?: 0 } ?: 0
        SkillLevelEditDialog(
            existing = current,
            nextSortOrder = (skillLevels.maxOfOrNull { it.sortOrder } ?: 0) + 1,
            assignedCount = assignedCount,
            isSaving = isSaving,
            onDismiss = {
                if (!isSaving) {
                    showCreateDialog = false
                    editingSkill = null
                }
            },
            onSave = { updated, syncWorkers, applyActual, applyComp ->
                onSaveSkill(updated, syncWorkers, applyActual, applyComp) {
                    showCreateDialog = false
                    editingSkill = null
                }
            }
        )
    }

    assignTargetSkill?.let { skill ->
        AssignWorkersToSkillDialog(
            skill = skill,
            employees = activeEmployees,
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
    assignedCount: Int,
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
                    OutlinedButton(
                        onClick = onSyncAssigned,
                        enabled = !isSaving,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sync $assignedCount", maxLines = 1)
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
        }
    }
}

@Composable
private fun SkillLevelEditDialog(
    existing: SkillLevel?,
    nextSortOrder: Int,
    assignedCount: Int,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (SkillLevel, Boolean, Boolean, Boolean) -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var shortCode by remember(existing) { mutableStateOf(existing?.shortCode.orEmpty()) }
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
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }
    var syncAssigned by remember(existing) { mutableStateOf(assignedCount > 0) }
    var applyActual by remember { mutableStateOf(true) }
    var applyComp by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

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

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(250) },
                    label = { Text("Trades / Notes (Optional)") },
                    placeholder = { Text("Fitter, Mason, Helper...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (existing != null && assignedCount > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { syncAssigned = !syncAssigned }
                    ) {
                        Checkbox(checked = syncAssigned, onCheckedChange = { syncAssigned = it })
                        Text(
                            text = "Update rates for all $assignedCount assigned worker(s)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (syncAssigned) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { applyActual = !applyActual }
                            ) {
                                Checkbox(checked = applyActual, onCheckedChange = { applyActual = it })
                                Text("Actual", style = MaterialTheme.typography.bodySmall)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { applyComp = !applyComp }
                            ) {
                                Checkbox(checked = applyComp, onCheckedChange = { applyComp = it })
                                Text("Compliance", style = MaterialTheme.typography.bodySmall)
                            }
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
                    onSave(
                        SkillLevel(
                            id = existing?.id.orEmpty(),
                            userId = existing?.userId.orEmpty(),
                            name = cleanName,
                            shortCode = shortCode.trim().uppercase(),
                            actualDailyRate = actualDaily.toDoubleOrNull() ?: 0.0,
                            actualOtHourlyRate = actualOt.toDoubleOrNull() ?: 0.0,
                            complianceDailyRate = compDaily.toDoubleOrNull() ?: 0.0,
                            complianceOtHourlyRate = compOt.toDoubleOrNull() ?: 0.0,
                            sortOrder = existing?.sortOrder ?: nextSortOrder,
                            notes = notes.trim()
                        ),
                        syncAssigned,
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
}

@Composable
private fun AssignWorkersToSkillDialog(
    skill: SkillLevel,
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
        title = { Text("Assign Crew to ${skill.name}") },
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
