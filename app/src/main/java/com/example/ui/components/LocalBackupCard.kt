package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.ui.theme.JetBrainsMono
import com.example.util.AppUpdater
import com.example.util.BackupPreview
import com.example.util.LocalBackupManager
import com.example.util.LocalBackupMeta
import kotlinx.coroutines.launch

@Composable
fun LocalBackupSettingsCard(
    backupBusy: Boolean,
    includePhotos: Boolean,
    onIncludePhotosChange: (Boolean) -> Unit,
    onBuildBackupJson: () -> Pair<String, Int>,
    onShareBackup: () -> Unit,
    onRestoreBackup: (BackupPreview, () -> Unit) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lastMeta by remember { mutableStateOf(LocalBackupManager.getLastBackupMeta(context)) }
    var savingLocal by remember { mutableStateOf(false) }
    var pendingPreview by remember { mutableStateOf<BackupPreview?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        savingLocal = true
        scope.launch {
            val (json, count) = onBuildBackupJson()
            val res = LocalBackupManager.writeBackupToUri(context, uri, json)
            savingLocal = false
            res.fold(
                onSuccess = { bytes ->
                    LocalBackupManager.recordBackupSaved(context, bytes, count)
                    lastMeta = LocalBackupManager.getLastBackupMeta(context)
                    onShowMessage("Local backup saved ($count records, ${LocalBackupManager.formatSize(bytes)})")
                },
                onFailure = { err ->
                    onShowMessage(err.message ?: "Could not save local backup.")
                }
            )
        }
    }

    val openLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = LocalBackupManager.readBackupFromUri(context, uri)
            res.fold(
                onSuccess = { preview -> pendingPreview = preview },
                onFailure = { err -> onShowMessage(err.message ?: "Could not read backup file.") }
            )
        }
    }

    val busy = backupBusy || savingLocal

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("local_backup_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Backup,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Offline Local Backup & Restore",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Works even with zero signal — survives uninstall & updates",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val statusBg = if (lastMeta.lastBackupAtMs > 0L) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
            }
            val statusFg = if (lastMeta.lastBackupAtMs > 0L) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onTertiaryContainer
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = statusBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (lastMeta.lastBackupAtMs > 0L) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = statusFg,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (lastMeta.lastBackupAtMs > 0L) {
                            "Last backup: ${AppUpdater.formatTimestamp(lastMeta.lastBackupAtMs)} • ${lastMeta.lastBackupRecords} records (${LocalBackupManager.formatSize(lastMeta.lastBackupBytes)})"
                        } else {
                            "No local backup saved yet. Save one before uninstalling or updating."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                        color = statusFg
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Include photos & KYC scans",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (includePhotos) "Full archive (larger file)" else "Compact text & GST backup (recommended)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = includePhotos,
                    onCheckedChange = onIncludePhotosChange,
                    enabled = !busy,
                    modifier = Modifier.testTag("local_backup_include_photos_switch")
                )
            }

            Button(
                onClick = { saveLauncher.launch(LocalBackupManager.suggestedFileName()) },
                enabled = !busy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("local_backup_save_btn")
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Working…")
                } else {
                    Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save Backup to Phone", fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onShareBackup,
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("local_backup_share_btn")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share Copy")
                }
                OutlinedButton(
                    onClick = { openLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("local_backup_restore_btn")
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Restore JSON")
                }
            }
        }
    }

    pendingPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = { if (!busy) pendingPreview = null },
            title = { Text("Restore Local Backup?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "CrewBook v${preview.appVersion} (Build ${preview.versionCode})" +
                            if (preview.createdAtMs > 0L) " • ${AppUpdater.formatTimestamp(preview.createdAtMs)}" else "",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "• ${preview.firmCount} firms, ${preview.skillCount} rate cards, ${preview.employeeCount} workers\n" +
                            "• ${preview.attendanceCount} attendance rows, ${preview.slipCount} slips\n" +
                            "• ${preview.advanceCount} advances, ${preview.expenseCount} expenses, ${preview.docCount} KYC docs\n" +
                            "• GST Billing backup: ${if (preview.hasGstBackup) "Included" else "None"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Records are safely merged (existing newer data won't be wiped).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRestoreBackup(preview) {
                            pendingPreview = null
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("local_backup_confirm_restore_btn")
                ) {
                    Text(if (busy) "Restoring…" else "Restore Now")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingPreview = null },
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
