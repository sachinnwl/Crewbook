package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.util.AppUpdater
import com.example.util.UpdateConfig
import com.example.util.UpdateState

@Composable
fun AppUpdateDialog(
    state: UpdateState,
    onDownload: () -> Unit,
    onInstallOrPermission: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    when (state) {
        is UpdateState.UpdateAvailable -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = {
                    Text(
                        text = "Update Available (v${state.metadata.versionName})",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Installed: v${AppUpdater.currentVersionName} (build ${AppUpdater.currentVersionCode}) → New: v${state.metadata.versionName} (build ${state.metadata.versionCode})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (state.metadata.releaseNotes.isNotBlank()) {
                            Text(
                                text = state.metadata.releaseNotes,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Text(
                            text = "All your login info, firms, crew records, and salary slips stay untouched when updating.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onDownload,
                        modifier = Modifier.testTag("update_download_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Download & Update")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Later")
                    }
                }
            )
        }

        is UpdateState.Downloading -> {
            val hasTotal = state.totalBytes > 0L
            val progress = if (hasTotal) {
                (state.bytesDownloaded.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else 0f
            val pct = (progress * 100).toInt()

            AlertDialog(
                onDismissRequest = {},
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = {
                    Text("Downloading v${state.metadata.versionName}", fontWeight = FontWeight.Bold)
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (hasTotal) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            )
                            Text(
                                text = "$pct%  •  ${AppUpdater.formatBytes(state.bytesDownloaded)} of ${AppUpdater.formatBytes(state.totalBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            )
                            Text(
                                text = "Downloaded ${AppUpdater.formatBytes(state.bytesDownloaded)}...",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(
                        onClick = onCancelDownload,
                        modifier = Modifier.testTag("update_cancel_download_button")
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }

        is UpdateState.ReadyToInstall -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = if (state.needsInstallPermission) Icons.Rounded.Security else Icons.Rounded.InstallMobile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = {
                    Text(
                        text = if (state.needsInstallPermission) "Allow One-Time Permission" else "Ready to Install",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = if (state.needsInstallPermission) {
                            "CrewBook v${state.metadata.versionName} is downloaded. Enable \"Allow from this source\" for CrewBook on the next screen, then tap Install Now."
                        } else {
                            "CrewBook v${state.metadata.versionName} is downloaded and verified. Tap Install Now, then confirm \"Update\" on Android's popup."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onInstallOrPermission,
                        modifier = Modifier.testTag("update_install_now_button")
                    ) {
                        Text(if (state.needsInstallPermission) "Open Permission" else "Install Now")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Later")
                    }
                }
            )
        }

        is UpdateState.Error -> {
            if (state.manual) {
                AlertDialog(
                    onDismissRequest = onDismiss,
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    title = {
                        Text("Update Failed", fontWeight = FontWeight.Bold)
                    },
                    text = {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    confirmButton = {
                        Button(onClick = onDismiss) {
                            Text("OK")
                        }
                    }
                )
            }
        }

        else -> Unit
    }
}

@Composable
fun AppUpdateSettingsCard(
    config: UpdateConfig,
    state: UpdateState,
    onSaveConfig: (repoInput: String, branch: String, token: String, autoCheck: Boolean, checkAfterSave: Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onOpenUpdateDialog: () -> Unit
) {
    val context = LocalContext.current
    var repoInput by remember(config.repoInput) { mutableStateOf(config.repoInput) }
    var branchInput by remember(config.branch) { mutableStateOf(config.cleanBranch) }
    var tokenInput by remember(config.githubToken) { mutableStateOf(config.githubToken) }
    var autoCheck by remember(config.autoCheckOnLaunch) { mutableStateOf(config.autoCheckOnLaunch) }
    var showTokenField by remember { mutableStateOf(config.githubToken.isNotBlank()) }
    var tokenVisible by remember { mutableStateOf(false) }

    val isBusy = state is UpdateState.Checking || state is UpdateState.Downloading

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "In-App Updates",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Installed: v${AppUpdater.currentVersionName} (build ${AppUpdater.currentVersionCode})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (config.lastCheckedAtMs > 0L) {
                    Text(
                        text = AppUpdater.formatTimestamp(config.lastCheckedAtMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Live status banner
            when (state) {
                is UpdateState.UpToDate -> {
                    StatusStrip(
                        icon = Icons.Rounded.CheckCircle,
                        text = "You're up to date on v${state.currentVersionName} (build ${state.currentVersionCode}).",
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                is UpdateState.UpdateAvailable -> {
                    StatusStrip(
                        icon = Icons.Rounded.SystemUpdate,
                        text = "New version v${state.metadata.versionName} is ready to download!",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                is UpdateState.ReadyToInstall -> {
                    StatusStrip(
                        icon = Icons.Rounded.InstallMobile,
                        text = "v${state.metadata.versionName} downloaded — tap Install below.",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                is UpdateState.Error -> {
                    if (state.manual) {
                        StatusStrip(
                            icon = Icons.Rounded.ErrorOutline,
                            text = state.message,
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                else -> Unit
            }

            OutlinedTextField(
                value = repoInput,
                onValueChange = { repoInput = it },
                label = { Text("GitHub Repository") },
                placeholder = { Text("username/CrewBook") },
                supportingText = { Text("Paste username/repo or your full GitHub link once.") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("updater_repo_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = branchInput,
                    onValueChange = { branchInput = it },
                    label = { Text("Branch") },
                    placeholder = { Text("main") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(0.45f)
                )
                Row(
                    modifier = Modifier.weight(0.55f),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auto-check",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = autoCheck,
                        onCheckedChange = { checked ->
                            autoCheck = checked
                            onSaveConfig(repoInput, branchInput, tokenInput, checked, false)
                        },
                        modifier = Modifier.testTag("updater_autocheck_switch")
                    )
                }
            }

            if (showTokenField) {
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("GitHub Token (private repos only)") },
                    placeholder = { Text("github_pat_...") },
                    singleLine = true,
                    visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { tokenVisible = !tokenVisible }) {
                            Icon(
                                imageVector = if (tokenVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (tokenVisible) "Hide token" else "Show token"
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                TextButton(
                    onClick = { showTokenField = true },
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Text("Repo is private? Add access token")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state is UpdateState.UpdateAvailable || state is UpdateState.ReadyToInstall || state is UpdateState.Downloading) {
                    Button(
                        onClick = onOpenUpdateDialog,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("updater_open_dialog_button")
                    ) {
                        Text(
                            when (state) {
                                is UpdateState.ReadyToInstall -> "Install Update"
                                is UpdateState.Downloading -> "View Progress"
                                else -> "Update Now"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = onCheckNow,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Re-check", modifier = Modifier.size(18.dp))
                    }
                } else {
                    Button(
                        onClick = {
                            onSaveConfig(repoInput, branchInput, tokenInput, autoCheck, true)
                        },
                        enabled = !isBusy && repoInput.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("updater_check_button")
                    ) {
                        if (state is UpdateState.Checking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Checking GitHub...")
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Save & Check for Updates", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (AppUpdater.normalizeGitHubRepo(repoInput) == null && repoInput.isNotBlank()) {
                Text(
                    text = "Format should be username/repo (for example: sachin/CrewBook).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (state is UpdateState.ReadyToInstall && !AppUpdater.canInstallPackages(context)) {
                Text(
                    text = "One-time step: allow \"Install unknown apps\" for CrewBook when prompted.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatusStrip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
