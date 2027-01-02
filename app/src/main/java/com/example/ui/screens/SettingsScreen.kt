package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppThemeMode
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.ui.components.AppUpdateSettingsCard
import com.example.ui.components.CategoryIconTile
import com.example.ui.components.CategoryTone
import com.example.ui.components.CompactEmptyState
import com.example.ui.components.LocalBackupSettingsCard
import com.example.ui.components.ThemeModePicker
import com.example.ui.components.categoryToneColors
import com.example.ui.components.pressScale
import com.example.ui.theme.JetBrainsMono
import com.example.util.BackupPreview
import com.example.util.UpdateConfig
import com.example.util.UpdateState

private enum class MoreTab(val label: String, val icon: ImageVector) {
    HUB("Tools Hub", Icons.Rounded.Apps),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

private data class HubToolEntry(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val tone: CategoryTone,
    val badgeText: String? = null,
    val badgeIsWarning: Boolean = false,
    val testTag: String,
    val keywords: String = "",
    val onClick: () -> Unit
)

private data class HubToolGroup(
    val title: String,
    val tone: CategoryTone,
    val tools: List<HubToolEntry>
)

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
    onOpenGstBilling: () -> Unit = {},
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
    gstAlertCount: Int = 0,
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
    onAddFirm: (BusinessProfile, com.example.data.model.GstFirmSettings, () -> Unit) -> Unit = { _, _, done -> done() },
    onDeleteFirm: (firmId: String, companyName: String, onDeleted: () -> Unit) -> Unit = { _, _, done -> done() },
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    onThemeModeChange: (AppThemeMode) -> Unit = {},
    localBackupBusy: Boolean = false,
    localBackupIncludePhotos: Boolean = false,
    onLocalBackupIncludePhotosChange: (Boolean) -> Unit = {},
    onBuildLocalBackupJson: () -> Pair<String, Int> = { "" to 0 },
    onShareLocalBackup: () -> Unit = {},
    onRestoreLocalBackup: (BackupPreview, () -> Unit) -> Unit = { _, done -> done() },
    onLocalBackupMessage: (String) -> Unit = {}
) {
    var activeTab by rememberSaveable { mutableStateOf(MoreTab.HUB) }
    var hubQuery by remember { mutableStateOf("") }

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

    val totalAttentionCount = pendingLifecycleCount + pendingBankIssuesCount + overdueRaBillsCount +
        expiringComplianceCount + openIncidentsCount + pendingPcCount

    val hubGroups = remember(
        skillLevelsCount, unreturnedPpeCount, openHeadcountCount, pendingBankIssuesCount,
        pendingLifecycleCount, overdueRaBillsCount, expiringComplianceCount, openIncidentsCount,
        pendingPcCount, pcAccessEnabled
    ) {
        listOf(
            HubToolGroup(
                title = "People & Lifecycle",
                tone = CategoryTone.INDIGO,
                tools = listOf(
                    HubToolEntry(
                        icon = Icons.Rounded.SwapHoriz,
                        title = "Lifecycle & F&F Hub",
                        subtitle = "Joiners, site transfers, EPFO/ESIC exits & F&F",
                        tone = CategoryTone.INDIGO,
                        badgeText = if (pendingLifecycleCount > 0) "$pendingLifecycleCount pending" else null,
                        badgeIsWarning = pendingLifecycleCount > 0,
                        testTag = "settings_lifecycle_row",
                        keywords = "joiner transfer exit fnf settlement epfo esic",
                        onClick = onOpenLifecycle
                    ),
                    HubToolEntry(
                        icon = Icons.Rounded.Description,
                        title = "HR Letters & Gate Passes",
                        subtitle = "Offer, Re-appointment, Promotion & Gate Pass PDFs",
                        tone = CategoryTone.INDIGO,
                        testTag = "settings_hr_letters_row",
                        keywords = "offer appointment promotion hike experience letter gate pass pdf",
                        onClick = onOpenHrLetters
                    ),
                    HubToolEntry(
                        icon = Icons.Rounded.WorkOutline,
                        title = "Hiring Board",
                        subtitle = "Client manpower needs & candidate pipeline",
                        tone = CategoryTone.INDIGO,
                        badgeText = if (openHeadcountCount > 0) "$openHeadcountCount open" else null,
                        testTag = "settings_hiring_board_row",
                        keywords = "requisition recruitment candidate hire",
                        onClick = onOpenHiringBoard
                    ),
                    HubToolEntry(
                        icon = Icons.Rounded.HealthAndSafety,
                        title = "PPE & Uniform Log",
                        subtitle = "Track helmets, shoes, uniforms & returns",
                        tone = CategoryTone.INDIGO,
                        badgeText = if (unreturnedPpeCount > 0) "$unreturnedPpeCount out" else null,
                        testTag = "settings_ppe_log_row",
                        keywords = "safety helmet shoe jacket uniform tool return",
                        onClick = onOpenPpeLog
                    )
                )
            ),
            HubToolGroup(
                title = "Payroll & Advances",
                tone = CategoryTone.EMERALD,
                tools = listOf(
                    HubToolEntry(
                        icon = Icons.Rounded.WorkspacePremium,
                        title = "Skill Levels & Rates",
                        subtitle = "Strict per-site rate cards, 7-part breakup & copy Site A → B",
                        tone = CategoryTone.EMERALD,
                        badgeText = if (skillLevelsCount > 0) "$skillLevelsCount tiers" else null,
                        testTag = "settings_skill_levels_row",
                        keywords = "unskilled semi skilled high rate card breakup site copy",
                        onClick = onOpenSkillLevels
                    ),
                    HubToolEntry(
                        icon = Icons.Rounded.TableChart,
                        title = "All-in-One Data Importer",
                        subtitle = "Crew, Actual/Comp. Rates, Mandays, OT, Advances & Bank Excel",
                        tone = CategoryTone.SKY,
                        testTag = "settings_all_in_one_importer_row",
                        keywords = "import export bulk template workbook actual compliance rate mandays ot upload",
                        onClick = onOpenAllInOneImport
                    ),
                    HubToolEntry(
                        icon = Icons.Rounded.AccountBalance,
                        title = "Bank NEFT Payout",
                        subtitle = "HDFC, ICICI, SBI export & Excel bank import",
                        tone = CategoryTone.EMERALD,
                        badgeText = if (pendingBankIssuesCount > 0) "$pendingBankIssuesCount missing" else null,
                        badgeIsWarning = pendingBankIssuesCount > 0,
                        testTag = "settings_bank_payout_row",
                        keywords = "hdfc icici sbi ifsc account payout transfer",
                        onClick = onOpenBankPayout
                    ),
                    HubToolEntry(
                        icon = Icons.Rounded.Calculate,
                        title = "Bonus & Gratuity",
                        subtitle = "8.33%–20% FY Bonus & 15/26 Gratuity calc",
                        tone = CategoryTone.EMERALD,
                        testTag = "settings_bonus_gratuity_row",
                        keywords = "statutory annual calculator fy",
                        onClick = onOpenBonusGratuity
                    )
                )
            ),
            HubToolGroup(
                title = "Billing & Compliance",
                tone = CategoryTone.AMBER,
                tools = listOf(
                    HubToolEntry(
                        icon = Icons.Rounded.Description,
                        title = "Invoices, Books & Stock",
                        subtitle = "Clean A4 Invoices, Quotes, Party Ledgers, Cash Book & Stock",
                        tone = CategoryTone.EMERALD,
                        badgeText = if (gstAlertCount > 0) "$gstAlertCount alert${if (gstAlertCount == 1) "" else "s"}" else "NEW",
                        badgeIsWarning = gstAlertCount > 0,
                        testTag = "settings_gst_billing_row",
                        keywords = "invoice quotation bill of supply credit note challan ledger cash bank books stock inventory",
                        onClick = onOpenGstBilling
                    ),
                    HubToolEntry(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "Client RA Bills",
                        subtitle = "Invoices, GST/TDS, collections & reminders",
                        tone = CategoryTone.AMBER,
                        badgeText = if (overdueRaBillsCount > 0) "$overdueRaBillsCount overdue" else null,
                        badgeIsWarning = overdueRaBillsCount > 0,
                        testTag = "settings_ra_bills_row",
                        keywords = "invoice bill receivable collection gst tds",
                        onClick = onOpenRaBills
                    ),
                    HubToolEntry(
                        icon = Icons.Rounded.FolderShared,
                        title = "CLRA Audit Registers",
                        subtitle = "Forms XIII, XVII, XXII & XXIII Excel / PDF",
                        tone = CategoryTone.AMBER,
                        testTag = "settings_clra_registers_row",
                        keywords = "audit labour form muster register",
                        onClick = onOpenClraRegisters
                    ),
                    HubToolEntry(
                        icon = Icons.Rounded.AccountBalance,
                        title = "Statutory Challans (PF / ESIC / PT)",
                        subtitle = "Monthly PF, ESIC, PTRC & MLWF challan summary",
                        tone = CategoryTone.AMBER,
                        testTag = "settings_challan_row",
                        keywords = "pf esic ptrc mlwf tax challan",
                        onClick = onOpenChallan
                    ),
                    HubToolEntry(
                        icon = Icons.Rounded.CalendarMonth,
                        title = "Compliance Calendar & Vault",
                        subtitle = "Statutory dates, licences & WC policy expiry",
                        tone = CategoryTone.AMBER,
                        badgeText = if (expiringComplianceCount > 0) "$expiringComplianceCount due" else null,
                        badgeIsWarning = expiringComplianceCount > 0,
                        testTag = "settings_compliance_vault_row",
                        keywords = "deadline expiry licence wc policy calendar",
                        onClick = onOpenComplianceVault
                    )
                )
            ),
            HubToolGroup(
                title = "Safety & Access",
                tone = CategoryTone.ROSE,
                tools = listOf(
                    HubToolEntry(
                        icon = Icons.Rounded.ReportProblem,
                        title = "Site Safety & HSE Register",
                        subtitle = "Injuries, near misses, claims & PDF reports",
                        tone = CategoryTone.ROSE,
                        badgeText = if (openIncidentsCount > 0) "$openIncidentsCount open" else null,
                        badgeIsWarning = openIncidentsCount > 0,
                        testTag = "settings_site_incidents_row",
                        keywords = "incident injury accident near miss safety",
                        onClick = onOpenSiteIncidents
                    ),
                    HubToolEntry(
                        icon = Icons.Rounded.Computer,
                        title = "PC & Desktop Access",
                        subtitle = "Approve laptop logins, 6-digit code & revoke PCs",
                        tone = CategoryTone.SLATE,
                        badgeText = when {
                            pendingPcCount > 0 -> "$pendingPcCount waiting"
                            !pcAccessEnabled -> "Paused"
                            else -> "Active"
                        },
                        badgeIsWarning = pendingPcCount > 0 || !pcAccessEnabled,
                        testTag = "settings_pc_access_row",
                        keywords = "web desktop browser pairing code security",
                        onClick = onOpenPcAccess
                    )
                )
            )
        )
    }

    val filteredGroups = remember(hubGroups, hubQuery) {
        val q = hubQuery.trim().lowercase()
        if (q.isEmpty()) hubGroups
        else hubGroups.mapNotNull { group ->
            val hits = group.tools.filter { t ->
                t.title.lowercase().contains(q) ||
                    t.subtitle.lowercase().contains(q) ||
                    t.keywords.lowercase().contains(q) ||
                    group.title.lowercase().contains(q)
            }
            if (hits.isEmpty()) null else group.copy(tools = hits)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .imePadding()
        ) {
            // Segmented Header: Tools Hub | Settings
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MoreTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        val bg = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent
                        val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(bg)
                                .clickable(role = Role.Tab) { activeTab = tab }
                                .testTag("more_tab_${tab.name.lowercase()}"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(tab.icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = fg,
                                maxLines = 1
                            )
                            if (tab == MoreTab.HUB && totalAttentionCount > 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                val (bfg, bbg) = categoryToneColors(CategoryTone.AMBER)
                                Surface(shape = RoundedCornerShape(999.dp), color = bbg) {
                                    Text(
                                        text = totalAttentionCount.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold,
                                        color = bfg,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = activeTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "more_tab_content",
                modifier = Modifier.weight(1f)
            ) { tab ->
                if (tab == MoreTab.HUB) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Hub Spotlight Filter
                        item {
                            OutlinedTextField(
                                value = hubQuery,
                                onValueChange = { hubQuery = it },
                                placeholder = {
                                    Text(
                                        "Find any tool (NEFT, CLRA, HR letter, bonus, PPE…)",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search tools") },
                                trailingIcon = {
                                    if (hubQuery.isNotEmpty()) {
                                        IconButton(onClick = { hubQuery = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("hub_search_input")
                            )
                        }

                        // Frequent Quick Tiles Strip (shown when search is empty)
                        if (hubQuery.isBlank()) {
                            item {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    HubShortcutTile(
                                        modifier = Modifier.weight(1f),
                                        icon = Icons.Rounded.TableChart,
                                        label = "Rate Excel",
                                        tone = CategoryTone.EMERALD,
                                        testTag = "settings_rate_excel_button",
                                        onClick = onOpenRateSheets
                                    )
                                    HubShortcutTile(
                                        modifier = Modifier.weight(1f),
                                        icon = Icons.Rounded.Gavel,
                                        label = "Statutory",
                                        tone = CategoryTone.AMBER,
                                        testTag = "settings_statutory_rules_button",
                                        onClick = onOpenDeductions
                                    )
                                    HubShortcutTile(
                                        modifier = Modifier.weight(1f),
                                        icon = Icons.Rounded.Payments,
                                        label = "Advance",
                                        tone = CategoryTone.INDIGO,
                                        testTag = "settings_advance_button",
                                        onClick = onOpenAdvances
                                    )
                                    HubShortcutTile(
                                        modifier = Modifier.weight(1f),
                                        icon = Icons.Rounded.TrendingUp,
                                        label = "Site Profit",
                                        tone = CategoryTone.SKY,
                                        testTag = "settings_site_profit_button",
                                        onClick = onOpenProfit
                                    )
                                }
                            }
                        }

                        if (filteredGroups.isEmpty()) {
                            item {
                                CompactEmptyState(
                                    icon = Icons.Rounded.Search,
                                    title = "No matching tool",
                                    subtitle = "No CrewBook module matched \"${hubQuery.trim()}\".",
                                    tone = CategoryTone.SLATE,
                                    actionLabel = "Clear Search",
                                    onAction = { hubQuery = "" }
                                )
                            }
                        } else {
                            filteredGroups.forEach { group ->
                                item(key = group.title) {
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = group.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${group.tools.size} tools",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            group.tools.forEachIndexed { idx, tool ->
                                                ManagerToolRow(
                                                    icon = tool.icon,
                                                    tone = tool.tone,
                                                    title = tool.title,
                                                    subtitle = tool.subtitle,
                                                    badgeText = tool.badgeText,
                                                    badgeIsWarning = tool.badgeIsWarning,
                                                    testTag = tool.testTag,
                                                    onClick = tool.onClick
                                                )
                                                if (idx < group.tools.lastIndex) {
                                                    HorizontalDivider(
                                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                                                        modifier = Modifier.padding(start = 68.dp, end = 16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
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

                        // Offline Local Backup & Restore Card
                        item {
                            LocalBackupSettingsCard(
                                backupBusy = localBackupBusy,
                                includePhotos = localBackupIncludePhotos,
                                onIncludePhotosChange = onLocalBackupIncludePhotosChange,
                                onBuildBackupJson = onBuildLocalBackupJson,
                                onShareBackup = onShareLocalBackup,
                                onRestoreBackup = onRestoreLocalBackup,
                                onShowMessage = onLocalBackupMessage
                            )
                        }

                        // Appearance: System / Light / Dark Theme Switcher
                        item {
                            ThemeModePicker(
                                currentMode = themeMode,
                                onSelectMode = onThemeModeChange
                            )
                        }

                        // Multi-Firm Letterhead & Profile Editor (collapsible)
                        item {
                            var showLetterheads by remember { mutableStateOf(false) }
                            var showAddFirmModal by remember { mutableStateOf(false) }
                            var confirmDeleteFirm by remember { mutableStateOf<BusinessProfile?>(null) }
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
                                            CategoryIconTile(
                                                icon = Icons.Rounded.Apartment,
                                                tone = CategoryTone.EMERALD,
                                                size = 38.dp,
                                                iconSize = 20.dp
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = "Firms & Letterheads (${firms.size})",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "Add multiple firms — isolated books, GST & sites",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        TextButton(onClick = { showLetterheads = !showLetterheads }) {
                                            Text(if (showLetterheads) "Hide" else "Manage")
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Button(
                                            onClick = { showAddFirmModal = true },
                                            enabled = !isSaving,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("settings_add_firm_button")
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Add New Firm", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = onCleanSiteTypos,
                                            enabled = !isSaving,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("clean_site_typos_button")
                                        ) {
                                            Text(
                                                text = "Verify Sites",
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    if (showLetterheads) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                firms.forEach { firm ->
                                                    FilterChip(
                                                        selected = editingFirmId == firm.id,
                                                        onClick = { editingFirmId = firm.id; errorMsg = null },
                                                        label = { Text(DefaultFirms.shortLabelFor(firm), maxLines = 1) }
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
                                            if (firms.size > 1 && activeFirm.id != DefaultFirms.UTILITY_ID && activeFirm.id != DefaultFirms.VEDANT_ID) {
                                                OutlinedButton(
                                                    onClick = { confirmDeleteFirm = activeFirm },
                                                    enabled = !isSaving,
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_delete_firm_button")
                                                ) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Remove ${activeFirm.companyName}", color = MaterialTheme.colorScheme.error, maxLines = 1)
                                                }
                                            }
                                        }
                                    }

                                    if (showAddFirmModal) {
                                        AddFirmDialog(
                                            existingFirmIds = firms.map { it.id }.toSet(),
                                            isBusy = isSaving,
                                            onDismiss = { showAddFirmModal = false },
                                            onCreateFirm = { profile, fs ->
                                                onAddFirm(profile, fs) {
                                                    editingFirmId = profile.id
                                                    showAddFirmModal = false
                                                    showLetterheads = true
                                                }
                                            }
                                        )
                                    }

                                    confirmDeleteFirm?.let { target ->
                                        AlertDialog(
                                            onDismissRequest = { confirmDeleteFirm = null },
                                            title = { Text("Remove ${target.companyName}?") },
                                            text = { Text("Removes this firm profile from the firm switcher. Existing invoices or employees linked to its ID are not automatically erased.") },
                                            confirmButton = {
                                                TextButton(onClick = {
                                                    confirmDeleteFirm = null
                                                    onDeleteFirm(target.id, target.companyName) {
                                                        editingFirmId = firms.firstOrNull { it.id != target.id }?.id.orEmpty()
                                                    }
                                                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                                            },
                                            dismissButton = {
                                                TextButton(onClick = { confirmDeleteFirm = null }) { Text("Cancel") }
                                            }
                                        )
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
                                        CategoryIconTile(
                                            icon = Icons.Rounded.AccountCircle,
                                            tone = CategoryTone.SLATE,
                                            size = 42.dp,
                                            iconSize = 24.dp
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
                                            .height(48.dp)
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
private fun HubShortcutTile(
    icon: ImageVector,
    label: String,
    tone: CategoryTone,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .pressScale(interactionSource, 0.95f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            CategoryIconTile(
                icon = icon,
                tone = tone,
                size = 38.dp,
                iconSize = 19.dp,
                cornerRadius = 11.dp
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ManagerToolRow(
    icon: ImageVector,
    tone: CategoryTone,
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
        CategoryIconTile(
            icon = icon,
            tone = tone,
            size = 40.dp,
            iconSize = 20.dp,
            cornerRadius = 12.dp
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badgeText != null) {
            val (fg, bg) = categoryToneColors(if (badgeIsWarning) CategoryTone.ROSE else tone)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = bg
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    fontWeight = FontWeight.Bold,
                    color = fg,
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
