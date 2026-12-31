package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMono
import com.example.util.AppChangelog
import com.example.util.AppReleaseNote
import com.example.util.AppUpdater
import com.example.util.ReleaseChangelogSection
import com.example.util.UpdateConfig
import com.example.util.UpdateState

@Composable
fun AppVersionBadgeButton(
    hasUpdate: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (hasUpdate) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        border = if (hasUpdate) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier
            .padding(end = 8.dp)
            .testTag("topbar_version_badge")
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 34.dp)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (hasUpdate) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            Text(
                text = "v${AppUpdater.currentVersionName}",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = if (hasUpdate) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun VersionChangelogDialog(
    config: UpdateConfig,
    state: UpdateState,
    onCheckNow: () -> Unit,
    onOpenUpdateFlow: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val hasUpdate = state is UpdateState.UpdateAvailable || state is UpdateState.ReadyToInstall || state is UpdateState.Downloading

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (hasUpdate) Icons.Rounded.SystemUpdate else Icons.Rounded.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "CrewBook v${AppUpdater.currentVersionName} (Build ${AppUpdater.currentVersionCode})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (state) {
                    is UpdateState.UpToDate -> StatusStrip(
                        icon = Icons.Rounded.CheckCircle,
                        text = "Latest version installed via ${state.sourceLabel} (${AppUpdater.formatTimestamp(state.checkedAtMs)}).",
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    is UpdateState.UpdateAvailable -> StatusStrip(
                        icon = Icons.Rounded.SystemUpdate,
                        text = "Update available: v${state.metadata.versionName} (Build ${state.metadata.versionCode}) • ${state.metadata.sourceLabel}",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    is UpdateState.ReadyToInstall -> StatusStrip(
                        icon = Icons.Rounded.InstallMobile,
                        text = "v${state.metadata.versionName} is downloaded and ready to install.",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    is UpdateState.Checking -> StatusStrip(
                        icon = Icons.Rounded.Refresh,
                        text = "Checking GitHub for a newer version...",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    is UpdateState.Error -> StatusStrip(
                        icon = Icons.Rounded.ErrorOutline,
                        text = state.message,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                    is UpdateState.NotConfigured -> StatusStrip(
                        icon = Icons.Rounded.SystemUpdate,
                        text = "Set your GitHub repo once in More → In-App Updates to enable one-tap updates.",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> Unit
                }

                if (state is UpdateState.UpdateAvailable) {
                    if (state.metadata.changelogSections.isNotEmpty()) {
                        CategorizedChangelogView(
                            versionName = state.metadata.versionName,
                            versionCode = state.metadata.versionCode,
                            date = state.metadata.publishedAt.ifBlank { "New Release" },
                            sections = state.metadata.changelogSections
                        )
                        HorizontalDivider()
                    } else {
                        val bullets = state.metadata.changes.ifEmpty {
                            listOfNotNull(state.metadata.releaseNotes.takeIf { it.isNotBlank() })
                        }
                        if (bullets.isNotEmpty()) {
                            ReleaseBlock(
                                versionName = state.metadata.versionName,
                                versionCode = state.metadata.versionCode,
                                date = state.metadata.publishedAt.ifBlank { "New Release" },
                                badge = "New",
                                changes = bullets
                            )
                            HorizontalDivider()
                        }
                    }
                }

                Text(
                    text = "What's New / Version History",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                AppChangelog.history.forEachIndexed { idx, entry ->
                    ReleaseBlock(
                        versionName = entry.versionName,
                        versionCode = entry.versionCode,
                        date = entry.date,
                        badge = if (entry.versionCode == AppUpdater.currentVersionCode) "Installed" else null,
                        changes = entry.changes
                    )
                    if (idx < AppChangelog.history.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        },
        confirmButton = {
            when {
                hasUpdate -> Button(
                    onClick = {
                        onDismiss()
                        onOpenUpdateFlow()
                    },
                    modifier = Modifier.testTag("changelog_update_now_button")
                ) {
                    Text(if (state is UpdateState.ReadyToInstall) "Install Now" else "Update Now")
                }
                config.isConfigured -> Button(
                    onClick = onCheckNow,
                    enabled = state !is UpdateState.Checking,
                    modifier = Modifier.testTag("changelog_check_updates_button")
                ) {
                    Text(if (state is UpdateState.Checking) "Checking..." else "Check for Updates")
                }
                else -> Button(
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                    modifier = Modifier.testTag("changelog_setup_updater_button")
                ) {
                    Text("Set Up Updates")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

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
            val bullets = state.metadata.changes.ifEmpty {
                listOfNotNull(state.metadata.releaseNotes.takeIf { it.isNotBlank() })
            }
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Installed: v${AppUpdater.currentVersionName} (build ${AppUpdater.currentVersionCode}) → New: v${state.metadata.versionName} (build ${state.metadata.versionCode})",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.primary
                        )
                        StatusPill(
                            text = if (state.metadata.releaseTag.isNotBlank()) {
                                "${state.metadata.sourceLabel} • ${state.metadata.releaseTag}"
                            } else {
                                state.metadata.sourceLabel
                            },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (state.metadata.changelogSections.isNotEmpty()) {
                            CategorizedChangelogSections(sections = state.metadata.changelogSections)
                        } else if (bullets.isNotEmpty()) {
                            Text(
                                text = "What's new in v${state.metadata.versionName}:",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            bullets.forEach { change ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Text("• ", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    Text(text = change, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        Text(
                            text = "Your login, firms, crew records, and salary slips stay untouched when updating.",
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
                        Text("Update Now")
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
    onCancelCheck: () -> Unit = {},
    onOpenUpdateDialog: () -> Unit
) {
    val context = LocalContext.current
    var repoInput by remember(config.repoInput) { mutableStateOf(config.repoInput) }
    var branchInput by remember(config.branch) { mutableStateOf(config.cleanBranch) }
    var tokenInput by remember(config.githubToken) { mutableStateOf(config.githubToken) }
    var autoCheck by remember(config.autoCheckOnLaunch) { mutableStateOf(config.autoCheckOnLaunch) }
    var showTokenField by remember { mutableStateOf(config.githubToken.isNotBlank()) }
    var tokenVisible by remember { mutableStateOf(false) }
    var showChangelog by remember { mutableStateOf(false) }

    val isBusy = state is UpdateState.Checking || state is UpdateState.Downloading
    val isRepoValid = AppUpdater.normalizeGitHubRepo(repoInput) != null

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
                            text = "In-App Updates & Version",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val keyTag = remember(context) { AppUpdater.getInstalledShortKeyFingerprint(context) }
                        Text(
                            text = "Installed: v${AppUpdater.currentVersionName} (build ${AppUpdater.currentVersionCode}) • Key $keyTag",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.primary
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

            when (state) {
                is UpdateState.UpToDate -> {
                    StatusStrip(
                        icon = Icons.Rounded.CheckCircle,
                        text = "You're on the latest version: v${state.currentVersionName} (build ${state.currentVersionCode}).",
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                is UpdateState.UpdateAvailable -> {
                    StatusStrip(
                        icon = Icons.Rounded.SystemUpdate,
                        text = "New version v${state.metadata.versionName} (build ${state.metadata.versionCode}) is ready!",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                is UpdateState.ReadyToInstall -> {
                    StatusStrip(
                        icon = Icons.Rounded.InstallMobile,
                        text = "v${state.metadata.versionName} downloaded — tap Install Update below.",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                is UpdateState.Checking -> {
                    StatusStrip(
                        icon = Icons.Rounded.Refresh,
                        text = if (state.manual) "Checking GitHub for the latest version..." else "Auto-checking GitHub for updates...",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is UpdateState.Error -> {
                    StatusStrip(
                        icon = Icons.Rounded.ErrorOutline,
                        text = state.message,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
                else -> Unit
            }

            OutlinedTextField(
                value = repoInput,
                onValueChange = { repoInput = it },
                label = { Text("GitHub Repository") },
                placeholder = { Text(AppUpdater.DEFAULT_GITHUB_REPO) },
                supportingText = {
                    Text("Official update source: ${AppUpdater.DEFAULT_GITHUB_REPO} (${AppUpdater.DEFAULT_GITHUB_BRANCH})")
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("updater_repo_input")
            )
            if (repoInput.trim() != AppUpdater.DEFAULT_GITHUB_REPO || branchInput.trim().ifBlank { AppUpdater.DEFAULT_GITHUB_BRANCH } != AppUpdater.DEFAULT_GITHUB_BRANCH) {
                TextButton(
                    onClick = {
                        repoInput = AppUpdater.DEFAULT_GITHUB_REPO
                        branchInput = AppUpdater.DEFAULT_GITHUB_BRANCH
                        onSaveConfig(AppUpdater.DEFAULT_GITHUB_REPO, AppUpdater.DEFAULT_GITHUB_BRANCH, tokenInput, autoCheck, false)
                    },
                    modifier = Modifier
                        .align(Alignment.Start)
                        .testTag("updater_reset_default_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reset to Default (${AppUpdater.DEFAULT_GITHUB_REPO})")
                }
            }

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
                            .height(48.dp)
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
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Re-check", modifier = Modifier.size(18.dp))
                    }
                } else if (state is UpdateState.Checking) {
                    Button(
                        onClick = {},
                        enabled = false,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("updater_check_button")
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Checking GitHub...")
                    }
                    OutlinedButton(
                        onClick = onCancelCheck,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("updater_cancel_check_button")
                    ) {
                        Text("Cancel")
                    }
                } else {
                    Button(
                        onClick = {
                            onSaveConfig(repoInput, branchInput, tokenInput, autoCheck, true)
                        },
                        enabled = !isBusy && isRepoValid,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("updater_check_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save & Check for Updates", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (repoInput.isBlank()) {
                Text(
                    text = "Tap Reset to Default or enter ${AppUpdater.DEFAULT_GITHUB_REPO} to enable updates.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (!isRepoValid) {
                Text(
                    text = "Format should be username/repo (default: ${AppUpdater.DEFAULT_GITHUB_REPO}).",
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "What's New (Changelog)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                TextButton(
                    onClick = { showChangelog = !showChangelog },
                    modifier = Modifier.testTag("toggle_changelog_button")
                ) {
                    Text(if (showChangelog) "Hide" else "Show")
                    Icon(
                        imageVector = if (showChangelog) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (showChangelog) "Hide changelog" else "Show changelog",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(visible = showChangelog) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("changelog_scroll_box"),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AppChangelog.history.forEachIndexed { idx, entry ->
                                ReleaseBlock(
                                    versionName = entry.versionName,
                                    versionCode = entry.versionCode,
                                    date = entry.date,
                                    badge = if (entry.versionCode == AppUpdater.currentVersionCode) "Installed" else null,
                                    changes = entry.changes
                                )
                                if (idx < AppChangelog.history.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                }
                            }
                        }
                        Text(
                            text = "Scroll inside to view all ${AppChangelog.history.size} releases",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategorizedChangelogView(
    versionName: String,
    versionCode: Int,
    date: String,
    sections: List<ReleaseChangelogSection>
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "v$versionName (Build $versionCode)",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                StatusPill(
                    text = "New",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Text(
                text = date,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        CategorizedChangelogSections(sections = sections)
    }
}

@Composable
private fun CategorizedChangelogSections(sections: List<ReleaseChangelogSection>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        sections.forEach { section ->
            val accent = when {
                section.title.contains("Feature", ignoreCase = true) ||
                    section.title.contains("Highlight", ignoreCase = true) -> MaterialTheme.colorScheme.primary
                section.title.contains("Fix", ignoreCase = true) -> MaterialTheme.colorScheme.secondary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = section.title.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                section.items.forEach { item ->
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            text = "• ",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseBlock(
    versionName: String,
    versionCode: Int,
    date: String,
    badge: String?,
    changes: List<String>
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "v$versionName (Build $versionCode)",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!badge.isNullOrBlank()) {
                    StatusPill(
                        text = badge,
                        containerColor = if (badge == "New") MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (badge == "New") MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Text(
                text = date,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        changes.forEach { line ->
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = "• ",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatusStrip(
    icon: ImageVector,
    text: String,
    containerColor: Color,
    contentColor: Color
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
