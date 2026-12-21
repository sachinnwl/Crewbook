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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.example.data.seed.VedantRosterGroup
import com.example.data.seed.VedantVerifiedRoster
import com.example.ui.theme.JetBrainsMono
import com.example.util.EcrParser

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VedantVerifiedSyncCard(
    existingEmployees: List<Employee>,
    isSaving: Boolean,
    onConfirmSync: (defaultSiteLocation: String, includeLeftService: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var showPreviewList by remember { mutableStateOf(false) }
    var showSyncDialog by remember { mutableStateOf(false) }

    val syncedCounts = remember(existingEmployees) {
        val vedantEmps = existingEmployees.filter { it.firmId == DefaultFirms.VEDANT_ID }
        val uans = vedantEmps.mapNotNull { it.uanNumber.takeIf { u -> u.isNotBlank() } }.toSet()
        val esis = vedantEmps.mapNotNull { it.esiNumber.takeIf { e -> e.isNotBlank() } }.toSet()
        val names = vedantEmps.map { EcrParser.normalizeName(it.fullName) }.toSet()
        val activeSynced = VedantVerifiedRoster.entries
            .filter { it.group == VedantRosterGroup.ACTIVE_PF_ESIC }
            .count { entry ->
                (entry.uanNumber.isNotBlank() && uans.contains(entry.uanNumber)) ||
                    (entry.esiNumber.isNotBlank() && esis.contains(entry.esiNumber)) ||
                    names.contains(EcrParser.normalizeName(entry.fullName))
            }
        val totalSynced = VedantVerifiedRoster.entries.count { entry ->
            (entry.uanNumber.isNotBlank() && uans.contains(entry.uanNumber)) ||
                (entry.esiNumber.isNotBlank() && esis.contains(entry.esiNumber)) ||
                names.contains(EcrParser.normalizeName(entry.fullName))
        }
        activeSynced to totalSynced
    }
    val allActiveSynced = syncedCounts.first >= VedantVerifiedRoster.activeCount

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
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
                        .background(MaterialTheme.colorScheme.secondary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = "Verified Vedant ECR Roster",
                        tint = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vedant Nov 2026 Verified Sync",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "1-to-1 matched PF ECR + ESIC history • Zero duplicates",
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
                    text = "${VedantVerifiedRoster.activeCount} Active",
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
                StatusPill(
                    text = "${VedantVerifiedRoster.uniqueUanCount} UANs",
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                StatusPill(
                    text = "${VedantVerifiedRoster.inactiveCount} Left Service",
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.secondary
                )
                StatusPill(
                    text = "${VedantVerifiedRoster.ratedCount} Rates Ready",
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                StatusPill(
                    text = "${VedantVerifiedRoster.pfProfiledCount} DOB/DOJ",
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                StatusPill(
                    text = "${syncedCounts.second}/60 Synced",
                    containerColor = if (allActiveSynced) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surface,
                    contentColor = if (allActiveSynced) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "37 Active (all PF DOB/DOJ/Mobile matched) • 23 Inactive • Rates ₹7,89,697 • No extra inactive rows added.",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { showSyncDialog = true },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sync_verified_vedant_button")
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
                            text = if (allActiveSynced) "Re-check & Sync Vedant" else "Sync Vedant Crew (60)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                TextButton(
                    onClick = { showPreviewList = !showPreviewList },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("toggle_vedant_preview_button")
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
                    VedantRosterGroup.entries.forEach { group ->
                        val items = remember(group) {
                            VedantVerifiedRoster.entries.filter { it.group == group }
                        }
                        Text(
                            text = "${group.title} (${items.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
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
                                        if (entry.dailyRate > 0.0) add("P ₹${entry.dailyRate}")
                                        if (entry.otDayRate > 0.0) add("OT ₹${entry.otDayRate}/d")
                                        if (entry.uanNumber.isNotBlank()) add("UAN ${entry.uanNumber}")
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

    if (showSyncDialog) {
        VedantSyncOptionsDialog(
            isSaving = isSaving,
            onDismiss = { showSyncDialog = false },
            onConfirm = { site, includeLeft ->
                showSyncDialog = false
                onConfirmSync(site, includeLeft)
            }
        )
    }
}

@Composable
private fun VedantSyncOptionsDialog(
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (defaultSiteLocation: String, includeLeftService: Boolean) -> Unit
) {
    var defaultSite by remember { mutableStateOf("") }
    var includeLeftService by remember { mutableStateOf(true) }
    val countToSync = if (includeLeftService) VedantVerifiedRoster.entries.size else VedantVerifiedRoster.activeCount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Sync Vedant Engineering",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Synced strictly under Vedant Engineering Services. Existing rates, KYC details, and Utility records are never overwritten.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = defaultSite,
                    onValueChange = { defaultSite = it },
                    label = { Text("Company / Site Name (Optional)") },
                    placeholder = { Text("Leave blank to assign per employee later") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Include 23 Left-Service rows",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Saved as Inactive for complete ESIC history.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = includeLeftService,
                        onCheckedChange = { includeLeftService = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(defaultSite, includeLeftService) },
                enabled = !isSaving,
                modifier = Modifier.testTag("confirm_vedant_sync_dialog_button")
            ) {
                Text("Sync $countToSync Employees")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
