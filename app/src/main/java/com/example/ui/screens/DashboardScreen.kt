package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySlip
import com.example.ui.components.CategoryTone
import com.example.ui.components.CompactEmptyState
import com.example.ui.components.EmployeeAvatar
import com.example.ui.components.FirmSwitcherBar
import com.example.ui.components.PaymentStatusPill
import com.example.ui.theme.JetBrainsMono
import com.example.ui.viewmodel.DashboardSummary
import com.example.util.AnomalySeverity
import com.example.util.PayrollAnomaly
import com.example.util.PayrollCloseStep
import com.example.util.SiteHubRow
import com.example.util.rememberIsOnline
import java.util.Calendar

@Composable
fun DashboardScreen(
    summary: DashboardSummary,
    firms: List<BusinessProfile>,
    allEmployees: List<Employee> = emptyList(),
    selectedFirmId: String,
    userDisplayName: String,
    closeSteps: List<PayrollCloseStep> = emptyList(),
    anomalies: List<PayrollAnomaly> = emptyList(),
    siteHubRows: List<SiteHubRow> = emptyList(),
    onSelectFirm: (String) -> Unit,
    onAddEmployee: () -> Unit,
    onGenerateSlip: () -> Unit,
    onImportEcr: () -> Unit,
    onOpenSalarySheets: () -> Unit,
    onOpenRateSheets: () -> Unit,
    onOpenAdvances: () -> Unit = {},
    onOpenChallan: () -> Unit = {},
    onOpenProfit: () -> Unit = {},
    onOpenMandaysUpload: () -> Unit = {},
    onOpenOtDaysUpload: () -> Unit = {},
    onOpenBankPayout: () -> Unit = {},
    onOpenEmployees: (filterKycPending: Boolean) -> Unit,
    onOpenEmployee: (String) -> Unit = {},
    onOpenSite: (String) -> Unit = {},
    onOpenFirmSite: (firmId: String, site: String) -> Unit = { _, site -> onOpenSite(site) },
    onOpenSiteCommand: (firmId: String, site: String) -> Unit = onOpenFirmSite,
    onStepClick: (PayrollCloseStep) -> Unit = { onOpenSalarySheets() },
    onAnomalyClick: (PayrollAnomaly) -> Unit = { onOpenSalarySheets() },
    onOpenSlips: () -> Unit,
    onOpenSettings: () -> Unit,
    onShareSlip: (SalarySlip) -> Unit,
    onPreviewSlip: (SalarySlip) -> Unit
) {
    val context = LocalContext.current
    val isOnline = rememberIsOnline()
    var quickQuery by remember { mutableStateOf("") }
    var inboxExpanded by rememberSaveable { mutableStateOf(false) }
    var showPinned by rememberSaveable { mutableStateOf(summary.pinnedEmployees.isNotEmpty()) }
    var showCelebrations by rememberSaveable { mutableStateOf(false) }
    var showRecentSlips by rememberSaveable { mutableStateOf(false) }

    val quickMatches = remember(allEmployees, quickQuery) {
        val q = quickQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else allEmployees.filter { emp ->
            emp.fullName.lowercase().contains(q) ||
                emp.empCode.lowercase().contains(q) ||
                emp.mobileNumber.contains(q) ||
                emp.uanNumber.contains(q) ||
                emp.esiNumber.contains(q) ||
                emp.siteLocation.lowercase().contains(q) ||
                emp.aadhaarNumber.contains(q)
        }.take(6)
    }

    val activeFirm = firms.firstOrNull { it.id == selectedFirmId }
    val companyLabel = activeFirm?.companyName ?: "Utility & Vedant Group"
    val firstName = userDisplayName.substringBefore(" ").ifBlank { "Owner" }
    val greeting = remember(firstName) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val prefix = when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
        "$prefix, $firstName"
    }
    val monthLabel = PayrollFormatters.monthLabelFromKey(summary.currentMonthKey)
    val closeProgress = remember(closeSteps) {
        if (closeSteps.isEmpty()) 0f
        else {
            val core = closeSteps.filter { it.key.name != "OT" }
            if (core.isEmpty()) 0f else core.map { it.progress }.average().toFloat()
        }
    }
    val criticalCount = remember(anomalies) { anomalies.count { it.severity == AnomalySeverity.CRITICAL } }
    val warningCount = remember(anomalies) { anomalies.count { it.severity == AnomalySeverity.WARNING } }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWide = maxWidth >= 760.dp
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = if (isWide) 1140.dp else 640.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Firm Switcher
            item {
                FirmSwitcherBar(
                    firms = firms,
                    selectedFirmId = selectedFirmId,
                    onSelectFirm = onSelectFirm
                )
            }

            // 2. Living Executive Progress Hero
            item {
                ExecutiveProgressHero(
                    greeting = greeting,
                    firmTitle = companyLabel,
                    monthLabel = monthLabel,
                    isOnline = isOnline,
                    activeCrew = summary.activeEmployees,
                    payrollTotal = summary.currentMonthPayrollTotal,
                    closeProgress = closeProgress,
                    criticalCount = criticalCount,
                    warningCount = warningCount,
                    onOpenSheets = onOpenSalarySheets
                )
            }

            // 3. Animated KPI Strip
            item {
                HomeKpiStrip(
                    activeCrew = summary.activeEmployees,
                    paidSlipsCount = summary.currentMonthPaidCount,
                    pendingSlipsCount = summary.pendingSlipsCount,
                    alertsCount = anomalies.size,
                    pendingSlipsTotal = summary.pendingSlipsTotal,
                    onOpenCrew = { onOpenEmployees(false) },
                    onOpenSlips = onOpenSlips,
                    onOpenAlerts = { inboxExpanded = true }
                )
            }

            // 4. Color-Coded Quick Action Dock
            item {
                HomeQuickActionDock(
                    onAddEmployee = onAddEmployee,
                    onGenerateSlip = onGenerateSlip,
                    onOpenAdvances = onOpenAdvances,
                    onOpenMore = onOpenSettings
                )
            }

            // 5. Payroll Trend & Site Breakdown Mini-Charts
            if (summary.monthlyPayrollTrend.isNotEmpty() || siteHubRows.isNotEmpty()) {
                item {
                    HomeAnalyticsBand(
                        trendPoints = summary.monthlyPayrollTrend,
                        currentMonthKey = summary.currentMonthKey,
                        siteHubRows = siteHubRows,
                        isWide = isWide,
                        onOpenSiteCommand = onOpenSiteCommand
                    )
                }
            }

            // 6. 6-Step Monthly Payroll Flow
            if (closeSteps.isNotEmpty()) {
                item {
                    PayrollCloseFlowStrip(
                        steps = closeSteps,
                        onStepClick = onStepClick
                    )
                }
            }

            // 7 & 8. Smart Action Inbox + Contract Sites Hub (side-by-side on wide screens)
            if (isWide && siteHubRows.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            ActionInboxSection(
                                anomalies = anomalies,
                                expanded = inboxExpanded,
                                onToggleExpanded = { inboxExpanded = !inboxExpanded },
                                onActionClick = onAnomalyClick
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            ContractSitesHub(
                                sites = siteHubRows,
                                onOpenSiteCommand = onOpenSiteCommand
                            )
                        }
                    }
                }
            } else {
                item {
                    ActionInboxSection(
                        anomalies = anomalies,
                        expanded = inboxExpanded,
                        onToggleExpanded = { inboxExpanded = !inboxExpanded },
                        onActionClick = onAnomalyClick
                    )
                }

                if (siteHubRows.isNotEmpty()) {
                    item {
                        ContractSitesHub(
                            sites = siteHubRows,
                            onOpenSiteCommand = onOpenSiteCommand
                        )
                    }
                }
            }

            // 9. Instant Field Quick Find
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = quickQuery,
                        onValueChange = { quickQuery = it },
                        placeholder = {
                            Text(
                                "Quick find worker (name, code, mobile, UAN, site)…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                        trailingIcon = {
                            if (quickQuery.isNotEmpty()) {
                                IconButton(onClick = { quickQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("home_quick_find_input")
                    )

                    if (quickQuery.trim().isNotEmpty() && quickMatches.isEmpty()) {
                        CompactEmptyState(
                            icon = Icons.Rounded.Search,
                            title = "No matching worker",
                            subtitle = "Nothing matched \"${quickQuery.trim()}\". Try a name, employee code, mobile, UAN, or site.",
                            tone = CategoryTone.SLATE,
                            actionLabel = "Clear Search",
                            onAction = { quickQuery = "" }
                        )
                    } else if (quickMatches.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                quickMatches.forEachIndexed { idx, emp ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenEmployee(emp.id) }
                                            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        EmployeeAvatar(fullName = emp.fullName, size = 36.dp, photoBase64 = emp.photoBase64)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(emp.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            Text(
                                                listOfNotNull(
                                                    DefaultFirms.shortLabelForName(emp.firmName),
                                                    emp.siteLocation.takeIf { it.isNotBlank() },
                                                    emp.empCode.takeIf { it.isNotBlank() }
                                                ).joinToString(" • "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                        if (emp.mobileNumber.filter(Char::isDigit).length >= 10) {
                                            IconButton(onClick = {
                                                val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${emp.mobileNumber}"))
                                                context.startActivity(dial)
                                            }) {
                                                Icon(Icons.Rounded.Call, contentDescription = "Call ${emp.fullName}", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    if (idx < quickMatches.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 10. Collapsible: Pinned Key Crew
            if (summary.pinnedEmployees.isNotEmpty()) {
                item {
                    CollapsibleSectionCard(
                        title = "Pinned Key Crew",
                        badge = summary.pinnedEmployees.size.toString(),
                        expanded = showPinned,
                        onToggle = { showPinned = !showPinned },
                        testTag = "home_pinned_toggle"
                    ) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(summary.pinnedEmployees, key = { it.id }) { emp ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    onClick = { onOpenEmployee(emp.id) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        EmployeeAvatar(fullName = emp.fullName, size = 30.dp, photoBase64 = emp.photoBase64)
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(11.dp), tint = MaterialTheme.colorScheme.secondary)
                                                Text(emp.fullName.substringBefore(" "), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                            }
                                            Text(emp.siteLocation.ifBlank { DefaultFirms.shortLabelForName(emp.firmName) }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 11. Collapsible: Celebrations & Flagged Notes
            if (summary.upcomingCelebrations.isNotEmpty() || summary.flaggedNotesCount > 0) {
                item {
                    CollapsibleSectionCard(
                        title = "Reminders & Notes",
                        badge = (summary.upcomingCelebrations.size + summary.flaggedNotesCount).toString(),
                        expanded = showCelebrations,
                        onToggle = { showCelebrations = !showCelebrations },
                        testTag = "home_reminders_toggle"
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (summary.flaggedNotesCount > 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.clickable { onOpenEmployees(false) }
                                ) {
                                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                                    Text(
                                        "${summary.flaggedNotesCount} worker${if (summary.flaggedNotesCount == 1) "" else "s"} with flagged notes",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            summary.upcomingCelebrations.take(5).forEach { alert ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenEmployee(alert.employee.id) },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Cake, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(alert.employee.fullName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Text("${alert.type} • ${alert.displayDate}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        if (alert.daysAway == 0) "Today" else "In ${alert.daysAway}d",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 12. Collapsible: Recent Salary Slips
            if (summary.recentSlips.isNotEmpty()) {
                item {
                    CollapsibleSectionCard(
                        title = "Recent Salary Slips",
                        badge = summary.recentSlips.size.toString(),
                        expanded = showRecentSlips,
                        onToggle = { showRecentSlips = !showRecentSlips },
                        testTag = "home_recent_slips_toggle"
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            summary.recentSlips.take(5).forEach { slip ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPreviewSlip(slip) }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(slip.employeeName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            listOfNotNull(slip.siteLocation.takeIf { it.isNotBlank() }, slip.periodLabel).joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    Text(
                                        PayrollFormatters.formatInr(slip.netPay),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold
                                    )
                                    PaymentStatusPill(status = slip.paymentStatusEnum)
                                    IconButton(onClick = { onShareSlip(slip) }) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share slip", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            TextButton(onClick = onOpenSlips, modifier = Modifier.align(Alignment.End)) {
                                Text("View All Slips")
                            }
                        }
                    }
                }
            }
        }
    }
}
