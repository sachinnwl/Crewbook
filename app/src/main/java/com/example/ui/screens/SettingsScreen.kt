package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AppThemeMode
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.ui.components.AppUpdateSettingsCard
import com.example.ui.components.ThemeModePicker
import com.example.util.UpdateConfig
import com.example.util.UpdateState

@Composable
fun SettingsScreen(
    firms: List<BusinessProfile>,
    userEmail: String,
    isSaving: Boolean,
    onSaveProfile: (firmId: String, profile: BusinessProfile) -> Unit,
    onOpenEcrImport: () -> Unit,
    onOpenRateSheets: () -> Unit,
    onOpenDeductions: () -> Unit,
    onOpenAdvances: () -> Unit = {},
    onOpenProfit: () -> Unit = {},
    onOpenPpeLog: () -> Unit = {},
    onOpenHiringBoard: () -> Unit = {},
    onOpenBankPayout: () -> Unit = {},
    onOpenMandaysUpload: () -> Unit = {},
    onOpenOtDaysUpload: () -> Unit = {},
    onOpenLifecycle: () -> Unit = {},
    onOpenHrLetters: () -> Unit = {},
    onOpenRaBills: () -> Unit = {},
    onOpenClraRegisters: () -> Unit = {},
    onOpenChallan: () -> Unit = {},
    onOpenComplianceVault: () -> Unit = {},
    onOpenBonusGratuity: () -> Unit = {},
    onOpenSiteIncidents: () -> Unit = {},
    onOpenPcAccess: () -> Unit = {},
    onOpenAllInOneImport: () -> Unit = {},
    onOpenSkillLevels: () -> Unit = {},
    onOpenActualRates: () -> Unit = {},
    onOpenComplianceRates: () -> Unit = {},
    skillLevelsCount: Int = 0,
    unreturnedPpeCount: Int = 0,
    openHeadcountCount: Int = 0,
    pendingBankIssuesCount: Int = 0,
    pendingLifecycleCount: Int = 0,
    overdueRaBillsCount: Int = 0,
    expiringComplianceCount: Int = 0,
    openIncidentsCount: Int = 0,
    pendingPcCount: Int = 0,
    pcAccessEnabled: Boolean = true,
    onSignOut: () -> Unit,
    updateConfig: UpdateConfig = UpdateConfig(),
    updateState: UpdateState = UpdateState.NotConfigured,
    onSaveUpdateConfig: (repoInput: String, branch: String, token: String, autoCheck: Boolean, checkAfterSave: Boolean) -> Unit = { _, _, _, _, _ -> },
    onCheckForUpdates: () -> Unit = {},
    onCancelUpdateCheck: () -> Unit = {},
    onOpenUpdateDialog: () -> Unit = {},
    onCleanSiteTypos: () -> Unit = {},
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    onThemeModeChange: (AppThemeMode) -> Unit = {}
) {
    var editingFirmId by remember {
        mutableStateOf(firms.firstOrNull()?.id ?: DefaultFirms.UTILITY_ID)
    }
    val activeFirm = firms.firstOrNull { it.id == editingFirmId } ?: DefaultFirms.list.first()

    var companyName by remember(activeFirm) { mutableStateOf(activeFirm.companyName) }
    var shortCode by remember(activeFirm) { mutableStateOf(activeFirm.shortCode) }
    var sitesCsv by remember(activeFirm) { mutableStateOf(activeFirm.sitesList.joinToString(", ")) }
    var ownerName by remember(activeFirm) { mutableStateOf(activeFirm.ownerName) }
    var phone by remember(activeFirm) { mutableStateOf(activeFirm.phone) }
    var email by remember(activeFirm) { mutableStateOf(activeFirm.email.ifBlank { userEmail }) }
    var address by remember(activeFirm) { mutableStateOf(activeFirm.address) }
    var gstNumber by remember(activeFirm) { mutableStateOf(activeFirm.gstNumber) }
    var panNumber by remember(activeFirm) { mutableStateOf(activeFirm.panNumber) }
    var footer by remember(activeFirm) {
        mutableStateOf(
            activeFirm.defaultSlipFooter.ifBlank {
                "This is a computer-generated salary slip and does not require a physical signature."
            }
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        // In-App GitHub Updater Card
        item {
            AppUpdateSettingsCard(
                config = updateConfig,
                state = updateState,
                onSaveConfig = onSaveUpdateConfig,
                onCheckNow = onCheckForUpdates,
                onCancelCheck = onCancelUpdateCheck,
                onOpenUpdateDialog = onOpenUpdateDialog
            )
        }

        // Appearance: System / Light / Dark Theme Switcher
        item {
            ThemeModePicker(
                currentMode = themeMode,
                onSelectMode = onThemeModeChange
            )
        }

        // Compact Payroll Tools Row (Rate Excel + Statutory Rules; Challan removed from Firms & Settings)
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onOpenRateSheets,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settings_rate_excel_button")
                ) {
                    Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Rate Excel", maxLines = 1, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onOpenDeductions,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settings_statutory_rules_button")
                ) {
                    Text("Statutory Rules", maxLines = 1, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onOpenAdvances,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settings_advance_button")
                ) {
                    Text("Advance", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenProfit,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settings_site_profit_button")
                ) {
                    Text("Site Profit", maxLines = 1)
                }
            }
        }

        // Unified Manager Hub — 4 Clean Categories with Live Badges
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = "People & Lifecycle",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                    ManagerToolRow(
                        icon = Icons.Rounded.SwapHoriz,
                        title = "Lifecycle & F&F Hub",
                        subtitle = "Joiners, site transfers, EPFO/ESIC exits & F&F",
                        badgeText = if (pendingLifecycleCount > 0) "$pendingLifecycleCount pending" else null,
                        badgeIsWarning = pendingLifecycleCount > 0,
                        testTag = "settings_lifecycle_row",
                        onClick = onOpenLifecycle
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    ManagerToolRow(
                        icon = Icons.Rounded.Description,
                        title = "HR Letters & Gate Passes",
                        subtitle = "Offer, Experience & batch Gate Pass PDFs",
                        badgeText = null,
                        testTag = "settings_hr_letters_row",
                        onClick = onOpenHrLetters
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    ManagerToolRow(
                        icon = Icons.Rounded.WorkOutline,
                        title = "Hiring Board",
                        subtitle = "Client manpower needs & candidate pipeline",
                        badgeText = if (openHeadcountCount > 0) "$openHeadcountCount open" else null,
                        testTag = "settings_hiring_board_row",
                        onClick = onOpenHiringBoard
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    ManagerToolRow(
                        icon = Icons.Rounded.HealthAndSafety,
                        title = "PPE & Uniform Log",
                        subtitle = "Track helmets, shoes, uniforms & returns",
                        badgeText = if (unreturnedPpeCount > 0) "$unreturnedPpeCount out" else null,
                        testTag = "settings_ppe_log_row",
                        onClick = onOpenPpeLog
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = "Payroll & Advances",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                    ManagerToolRow(
                        icon = Icons.Rounded.WorkspacePremium,
                        title = "Skill Levels & Rates",
                        subtitle = "Set Actual & Compliance daily/OT rates per skill tier",
                        badgeText = if (skillLevelsCount > 0) "$skillLevelsCount tiers" else "NEW",
                        testTag = "settings_skill_levels_row",
                        onClick = onOpenSkillLevels
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    ManagerToolRow(
                        icon = Icons.Rounded.TableChart,
                        title = "Actual Rate Uploader",
                        subtitle = "Bulk Excel/CSV upload for direct payout rates & skills",
                        badgeText = null,
                        testTag = "settings_actual_rates_row",
                        onClick = onOpenActualRates
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    ManagerToolRow(
                        icon = Icons.Rounded.TableChart,
                        title = "Compliance Rate Uploader",
                        subtitle = "Bulk Excel/CSV upload for PF / ESIC sheet rates & skills",
                        badgeText = null,
                        testTag = "settings_compliance_rates_row",
                        onClick = onOpenComplianceRates
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    ManagerToolRow(
                        icon = Icons.Rounded.TableChart,
                        title = "All-in-One Data Importer",
                        subtitle = "6-tab Excel for Employees, Actual/Comp. Rates, Mandays, OT, Advances & Bank",
                        badgeText = null,
                        testTag = "settings_all_in_one_importer_row",
                        onClick = onOpenAllInOneImport
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    ManagerToolRow(
                        icon = Icons.Rounded.AccountBalance,
                        title = "Bank NEFT Payout",
                        subtitle = "HDFC, ICICI, SBI export & Excel bank import",
                        badgeText = if (pendingBankIssuesCount > 0) "$pendingBankIssuesCount missing" else null,
                        badgeIsWarning = pendingBankIssuesCount > 0,
                        testTag = "settings_bank_payout_row",
                        onClick = onOpenBankPayout
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    ManagerToolRow(
                        icon = Icons.Rounded.EventAvailable,
                        title = "Upload Mandays",
                        subtitle = "Firm & site Excel/CSV mandays import",
                        badgeText = null,
                        testTag = "settings_upload_mandays_row",
                        onClick = onOpenMandaysUpload
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    ManagerToolRow(
                        icon = Icons.Rounded.MoreTime,
                        title = "Upload OT Days",
                        subtitle = "Firm & site Excel/CSV OT days import",
                        badgeText = null,
                        testTag = "settings_upload_otdays_row",
                        onClick = onOpenOtDaysUpload
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    ManagerToolRow(
                        icon = Icons.Rounded.Calculate,
                        title = "Bonus & Gratuity",
                        subtitle = "8.33%–20% FY Bonus & 15/26 Gratuity calc",
                        badgeText = null,
                        testTag = "settings_bonus_gratuity_row",
                        onClick = onOpenBonusGratuity
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = "Billing & Compliance",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                    ManagerToolRow(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "Client RA Bills",
                        subtitle = "Invoices, GST/TDS, collections & reminders",
                        badgeText = if (overdueRaBillsCount > 0) "$overdueRaBillsCount overdue" else null,
                        badgeIsWarning = overdueRaBillsCount > 0,
                        testTag = "settings_ra_bills_row",
                        onClick = onOpenRaBills
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    ManagerToolRow(
                        icon = Icons.Rounded.FolderShared,
                        title = "CLRA Audit Registers",
                        subtitle = "Forms XIII, XVII, XXII & XXIII Excel / PDF",
                        badgeText = null,
                        testTag = "settings_clra_registers_row",
                        onClick = onOpenClraRegisters
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    ManagerToolRow(
                        icon = Icons.Rounded.AccountBalance,
                        title = "Statutory Challans (PF / ESIC / PT)",
                        subtitle = "Monthly PF, ESIC, PTRC & MLWF challan summary",
                        badgeText = null,
                        testTag = "settings_challan_row",
                        onClick = onOpenChallan
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    ManagerToolRow(
                        icon = Icons.Rounded.CalendarMonth,
                        title = "Compliance Calendar & Vault",
                        subtitle = "Statutory dates, licences & WC policy expiry",
                        badgeText = if (expiringComplianceCount > 0) "$expiringComplianceCount due" else null,
                        badgeIsWarning = expiringComplianceCount > 0,
                        testTag = "settings_compliance_vault_row",
                        onClick = onOpenComplianceVault
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = "Safety & Operations",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                    ManagerToolRow(
                        icon = Icons.Rounded.ReportProblem,
                        title = "Site Safety & HSE Register",
                        subtitle = "Injuries, near misses, claims & PDF reports",
                        badgeText = if (openIncidentsCount > 0) "$openIncidentsCount open" else null,
                        badgeIsWarning = openIncidentsCount > 0,
                        testTag = "settings_site_incidents_row",
                        onClick = onOpenSiteIncidents
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    ManagerToolRow(
                        icon = Icons.Rounded.Computer,
                        title = "PC & Desktop Access",
                        subtitle = "Approve laptop logins, 6-digit code & revoke PCs",
                        badgeText = when {
                            pendingPcCount > 0 -> "$pendingPcCount waiting"
                            !pcAccessEnabled -> "Paused"
                            else -> "Active"
                        },
                        badgeIsWarning = pendingPcCount > 0 || !pcAccessEnabled,
                        testTag = "settings_pc_access_row",
                        onClick = onOpenPcAccess
                    )
                }
            }
        }

        // Two-Firm Letterhead Editor (collapsible to keep More screen tight)
        item {
            var showLetterheads by remember { mutableStateOf(false) }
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
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                Icons.Rounded.Apartment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Firm Letterheads",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "PDF letterhead, GST, address & site presets",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(onClick = { showLetterheads = !showLetterheads }) {
                            Text(if (showLetterheads) "Hide" else "Edit")
                        }
                    }

                    OutlinedButton(
                        onClick = onCleanSiteTypos,
                        enabled = !isSaving,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("clean_site_typos_button")
                    ) {
                        Text(
                            text = "Clean Site Typos & Verify Firms",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    if (showLetterheads) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        firms.forEach { firm ->
                            FilterChip(
                                selected = editingFirmId == firm.id,
                                onClick = { editingFirmId = firm.id; errorMsg = null },
                                label = { Text(DefaultFirms.shortLabelFor(firm), maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = companyName,
                            onValueChange = { companyName = it; errorMsg = null },
                            label = { Text("Firm Name *") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(0.72f)
                                .testTag("settings_company_name_input")
                        )
                        OutlinedTextField(
                            value = shortCode,
                            onValueChange = { shortCode = it.uppercase().take(8) },
                            label = { Text("Code") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(0.28f)
                        )
                    }
                    OutlinedTextField(
                        value = ownerName,
                        onValueChange = { ownerName = it },
                        label = { Text("Owner / Authorized Signatory") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = sitesCsv,
                        onValueChange = { sitesCsv = it.take(500) },
                        label = { Text("Companies / Sites (comma-separated)") },
                        placeholder = { Text("Everest, Birlanu") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it.take(20) },
                            label = { Text("Phone") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it.take(120) },
                            label = { Text("Email") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it.take(250) },
                        label = { Text("Office / Registered Address") },
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = gstNumber,
                            onValueChange = { gstNumber = it.uppercase().take(20) },
                            label = { Text("GSTIN (Optional)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = panNumber,
                            onValueChange = { panNumber = it.uppercase().take(15) },
                            label = { Text("Firm PAN (Optional)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = footer,
                        onValueChange = { footer = it.take(250) },
                        label = { Text("PDF Slip Footer Note") },
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (errorMsg != null) {
                        Text(
                            text = errorMsg ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Button(
                        onClick = {
                            if (companyName.trim().isEmpty()) {
                                errorMsg = "Please enter the firm name."
                                return@Button
                            }
                            onSaveProfile(
                                activeFirm.id,
                                BusinessProfile(
                                    id = activeFirm.id,
                                    companyName = companyName.trim(),
                                    shortCode = shortCode.trim().uppercase(),
                                    ownerName = ownerName.trim(),
                                    phone = phone.trim(),
                                    email = email.trim(),
                                    address = address.trim(),
                                    gstNumber = gstNumber.trim().uppercase(),
                                    panNumber = panNumber.trim().uppercase(),
                                    sitesCsv = DefaultSites.toCsv(DefaultSites.parseCsv(sitesCsv)),
                                    defaultSlipFooter = footer.trim()
                                )
                            )
                        },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_company_profile_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Saving...")
                        } else {
                            Text("Save ${DefaultFirms.shortLabelFor(activeFirm)} Letterhead", fontWeight = FontWeight.Bold)
                        }
                    }
                        }
                    }
                }
            }
        }

        // Account & Sign Out
        item {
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Signed-in Account", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(userEmail.ifBlank { "Google Account" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    OutlinedButton(
                        onClick = { showSignOutDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign Out", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Sign Out?") },
            text = { Text("Your firm letterheads, employee records, and salary slips stay safely synced to your Google account.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    }
                ) {
                    Text("Sign Out", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ManagerToolRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    badgeText: String?,
    badgeIsWarning: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (badgeText != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (badgeIsWarning) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (badgeIsWarning) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
