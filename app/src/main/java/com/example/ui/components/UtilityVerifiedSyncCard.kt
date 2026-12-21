package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DefaultFirms
import com.example.data.model.Employee
import com.example.data.model.EmploymentStatus
import com.example.data.seed.UtilityRosterGroup
import com.example.data.seed.UtilityVerifiedRoster
import com.example.ui.theme.JetBrainsMono
import com.example.util.EcrParser

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UtilityVerifiedSyncCard(
    existingEmployees: List<Employee>,
    isSaving: Boolean,
    onConfirmSync: (groupASite: String, groupBSite: String, groupCSite: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showPreviewList by remember { mutableStateOf(false) }
    var showSiteDialog by remember { mutableStateOf(false) }

    val syncedCount = remember(existingEmployees) {
        val utilityEmps = existingEmployees.filter { it.firmId == DefaultFirms.UTILITY_ID }
        val uans = utilityEmps.mapNotNull { it.uanNumber.takeIf { u -> u.isNotBlank() } }.toSet()
        val esis = utilityEmps.mapNotNull { it.esiNumber.takeIf { e -> e.isNotBlank() } }.toSet()
        val names = utilityEmps.map { EcrParser.normalizeName(it.fullName) }.toSet()
        UtilityVerifiedRoster.entries.count { entry ->
            (entry.uanNumber.isNotBlank() && uans.contains(entry.uanNumber)) ||
                (entry.esiNumber.isNotBlank() && esis.contains(entry.esiNumber)) ||
                names.contains(EcrParser.normalizeName(entry.fullName))
        }
    }
    val allSynced = syncedCount >= UtilityVerifiedRoster.entries.size

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = "Verified ECR Roster",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Utility Nov 2026 Verified Sync",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Cross-checked PF ECR + both ESIC reports • Zero duplicates",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(
                    text = "${UtilityVerifiedRoster.entries.size} Unique",
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
                StatusPill(
                    text = "${UtilityVerifiedRoster.uniqueUanCount} UANs",
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                StatusPill(
                    text = "${UtilityVerifiedRoster.uniqueEsiCount} ESIC IPs",
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.secondary
                )
                StatusPill(
                    text = "${UtilityVerifiedRoster.ratedCount} Rates Ready",
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                StatusPill(
                    text = "${UtilityVerifiedRoster.pfProfiledCount} DOB/DOJ",
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                StatusPill(
                    text = "$syncedCount/45 Synced",
                    containerColor = if (allSynced) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = if (allSynced) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            Text(
                text = "32 Active (Nov sheet) • 13 Inactive • PF DOB, DOJ, gender, mobile & IFSC verified (no extra inactive rows added).",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { showSiteDialog = true },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sync_verified_utility_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Syncing...")
                    } else {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (allSynced) "Re-check & Sync (45)" else "Assign Sites & Sync (45)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                TextButton(
                    onClick = { showPreviewList = !showPreviewList },
                    modifier = Modifier.height(48.dp).testTag("toggle_verified_preview_button")
                ) {
                    Text(if (showPreviewList) "Hide" else "Review")
                    Icon(
                        imageVector = if (showPreviewList) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (showPreviewList) "Hide verified list" else "Show verified list",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(visible = showPreviewList) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UtilityRosterGroup.entries.forEach { group ->
                        val items = remember(group) {
                            UtilityVerifiedRoster.entries.filter { it.group == group }
                        }
                        Text(
                            text = "${group.title} (${items.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = group.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        items.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.fullName,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val ids = buildList {
                                        if (entry.department.isNotBlank()) add(entry.department)
                                        if (entry.dailyRate > 0.0) add("₹${entry.dailyRate.toInt()}/d")
                                        if (entry.otHourlyRate > 0.0) add("OT ₹${entry.otHourlyRate}/hr")
                                        if (entry.dateOfJoining.isNotBlank()) add("DOJ ${entry.dateOfJoining}")
                                        if (entry.uanNumber.isNotBlank()) add("UAN ${entry.uanNumber}")
                                        if (entry.esiNumber.isNotBlank()) add("ESI ${entry.esiNumber}")
                                    }.joinToString(" • ")
                                    Text(
                                        text = ids,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (entry.notes.isNotBlank()) {
                                        Text(
                                            text = entry.notes,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                                StatusPill(
                                    text = entry.status.label,
                                    containerColor = when (entry.status) {
                                        EmploymentStatus.ACTIVE -> MaterialTheme.colorScheme.tertiaryContainer
                                        EmploymentStatus.ON_LEAVE -> MaterialTheme.colorScheme.secondaryContainer
                                        EmploymentStatus.INACTIVE -> MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    contentColor = when (entry.status) {
                                        EmploymentStatus.ACTIVE -> MaterialTheme.colorScheme.onTertiaryContainer
                                        EmploymentStatus.ON_LEAVE -> MaterialTheme.colorScheme.onSecondaryContainer
                                        EmploymentStatus.INACTIVE -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }
        }
    }

    if (showSiteDialog) {
        UtilitySiteAssignmentDialog(
            isSaving = isSaving,
            onDismiss = { showSiteDialog = false },
            onConfirm = { aSite, bSite, cSite ->
                showSiteDialog = false
                onConfirmSync(aSite, bSite, cSite)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UtilitySiteAssignmentDialog(
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (groupASite: String, groupBSite: String, groupCSite: String) -> Unit
) {
    var groupASite by remember { mutableStateOf("Everest") }
    var groupBSite by remember { mutableStateOf("Birlanu") }
    var groupCSite by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Assign Sites Before Sync",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Choose which company/site each ESIC sub-code belongs to. Existing employee records, rates, and KYC edits will never be overwritten.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SiteGroupPicker(
                    title = "Everest — ESIC 36360011920010699 (27)",
                    subtitle = "7 Molding + 13 Job Work active • 7 inactive (0 days)",
                    selected = groupASite,
                    onSelect = { groupASite = it }
                )

                HorizontalDivider()

                SiteGroupPicker(
                    title = "Birlanu — ESIC 35360011920010699 (16)",
                    subtitle = "Confirmed from Nov CSV: 10 active (DOJ/DOB/OT loaded) + 6 left",
                    selected = groupBSite,
                    onSelect = { groupBSite = it }
                )

                HorizontalDivider()

                SiteGroupPicker(
                    title = "PF-Only Staff (2 crew)",
                    subtitle = "Neha Sachin, Sachin Macchindra Nawale",
                    selected = groupCSite,
                    onSelect = { groupCSite = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(groupASite, groupBSite, groupCSite) },
                enabled = !isSaving,
                modifier = Modifier.testTag("confirm_utility_sync_dialog_button")
            ) {
                Text("Sync 45 Employees")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SiteGroupPicker(
    title: String,
    subtitle: String,
    selected: String,
    onSelect: (String) -> Unit
) {
    val options = listOf("" to "Unassigned", "Everest" to "Everest", "Birlanu" to "Birlanu")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (value, label) ->
                FilterChip(
                    selected = selected == value,
                    onClick = { onSelect(value) },
                    label = { Text(label) }
                )
            }
        }
    }
}
