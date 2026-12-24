package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PendingActions
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultFirms
import com.example.data.model.Employee
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySlip
import com.example.ui.components.CrewBookSearchField
import com.example.ui.components.EmployeeAvatar
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FirmBadge
import com.example.ui.components.FirmSwitcherBar
import com.example.ui.components.KpiCard
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.SectionHeader
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.SlateNavy
import com.example.ui.theme.SlateNavyDark
import com.example.ui.theme.SlateNavyLight
import com.example.ui.viewmodel.CelebrationAlert
import com.example.ui.viewmodel.DashboardSummary
import com.example.ui.viewmodel.FirmSiteMatrixRow
import com.example.util.rememberIsOnline

@Composable
fun DashboardScreen(
    summary: DashboardSummary,
    firms: List<BusinessProfile>,
    allEmployees: List<Employee> = emptyList(),
    selectedFirmId: String,
    userDisplayName: String,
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
    onOpenSlips: () -> Unit,
    onOpenSettings: () -> Unit,
    onShareSlip: (SalarySlip) -> Unit,
    onPreviewSlip: (SalarySlip) -> Unit
) {
    val context = LocalContext.current
    val isOnline = rememberIsOnline()
    var quickQuery by remember { mutableStateOf("") }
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
    val companyLabel = activeFirm?.companyName
        ?: "Utility & Vedant Engineering"
    val greeting = if (userDisplayName.isNotBlank()) {
        "Hello, ${userDisplayName.substringBefore(" ")}"
    } else {
        "Contractor Overview"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Firm Switcher Chips
        item {
            FirmSwitcherBar(
                firms = firms,
                selectedFirmId = selectedFirmId,
                onSelectFirm = onSelectFirm
            )
        }

        // Executive Slate Navy Banner
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(listOf(SlateNavyDark, SlateNavy, SlateNavyLight))
                        )
                        .padding(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = companyLabel.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFBBF24),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = greeting,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.clickable(onClick = onOpenSettings)
                                ) {
                                    Text(
                                        text = PayrollFormatters.monthLabelFromKey(summary.currentMonthKey),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isOnline) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                        contentDescription = if (isOnline) "Online synced" else "Offline cached",
                                        tint = if (isOnline) Color(0xFF86EFAC) else Color(0xFFFDE68A),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (isOnline) "Synced" else "Offline cache",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOnline) Color(0xFF86EFAC) else Color(0xFFFDE68A)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onAddEmployee,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFF59E0B),
                                    contentColor = Color(0xFF0F172A)
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_add_employee_button")
                            ) {
                                Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Crew", style = MaterialTheme.typography.labelLarge)
                            }

                            OutlinedButton(
                                onClick = onGenerateSlip,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_generate_slip_button")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("New Slip", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }

        // Instant Field Quick Find
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CrewBookSearchField(
                    query = quickQuery,
                    onQueryChange = { quickQuery = it },
                    placeholder = "Quick find crew: name, mobile, UAN, ESI...",
                    testTag = "dashboard_quick_find_input"
                )
                if (quickQuery.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (quickMatches.isEmpty()) {
                            Text(
                                text = "No matching employee found.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        } else {
                            Column {
                                quickMatches.forEachIndexed { idx, emp ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                quickQuery = ""
                                                onOpenEmployee(emp.id)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        EmployeeAvatar(fullName = emp.fullName, photoBase64 = emp.photoBase64, size = 36.dp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = emp.fullName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = listOf(emp.siteLocation, emp.uanNumber.takeIf { it.isNotBlank() }?.let { "UAN $it" }.orEmpty())
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" • ")
                                                    .ifBlank { emp.firmName },
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (emp.mobileNumber.isNotBlank()) {
                                            IconButton(onClick = {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${emp.mobileNumber}")))
                                                }
                                            }) {
                                                Icon(
                                                    Icons.Rounded.Call,
                                                    contentDescription = "Call ${emp.fullName}",
                                                    tint = MaterialTheme.colorScheme.tertiary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (idx != quickMatches.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Pinned Key Crew Row
        if (summary.pinnedEmployees.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Pinned Contacts",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        summary.pinnedEmployees.forEach { emp ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.clickable { onOpenEmployee(emp.id) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    EmployeeAvatar(fullName = emp.fullName, photoBase64 = emp.photoBase64, size = 34.dp)
                                    Column {
                                        Text(
                                            text = emp.fullName.substringBefore(" "),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = emp.siteLocation.ifBlank { "Crew" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Firm × Site Headcount Matrix (when viewing All Firms)
        if (selectedFirmId == DefaultFirms.ALL_FIRMS_ID && summary.firmSiteMatrix.isNotEmpty()) {
            item {
                FirmSiteMatrixCard(
                    rows = summary.firmSiteMatrix,
                    onCellClick = onOpenFirmSite,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        // Upcoming Birthdays, Work Anniversaries & Flagged Notes Card
        if (summary.upcomingCelebrations.isNotEmpty() || summary.flaggedNotesCount > 0) {
            item {
                OwnerAlertsCard(
                    celebrations = summary.upcomingCelebrations,
                    flaggedNotesCount = summary.flaggedNotesCount,
                    onOpenEmployee = onOpenEmployee,
                    onWishWhatsApp = { alert ->
                        val digits = alert.employee.mobileNumber.filter { it.isDigit() }.let {
                            if (it.length == 12 && it.startsWith("91")) it.substring(2)
                            else if (it.length >= 10) it.takeLast(10) else it
                        }
                        if (digits.length == 10) {
                            val msg = if (alert.type == "Birthday") {
                                "Happy Birthday ${alert.employee.fullName.substringBefore(" ")}! Wishing you good health and success."
                            } else {
                                "Happy Work Anniversary ${alert.employee.fullName.substringBefore(" ")}! Thank you for your dedication."
                            }
                            runCatching {
                                val url = "https://wa.me/91$digits?text=${Uri.encode(msg)}"
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }.onFailure {
                                Toast.makeText(context, "Could not open WhatsApp", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        // Quick Two-Firm Overview when viewing All Firms
        if (selectedFirmId == DefaultFirms.ALL_FIRMS_ID) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FirmCountCard(
                        name = "Utility Engineering",
                        code = "UES",
                        count = summary.utilityCount,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectFirm(DefaultFirms.UTILITY_ID) }
                    )
                    FirmCountCard(
                        name = "Vedant Engineering",
                        code = "VES",
                        count = summary.vedantCount,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectFirm(DefaultFirms.VEDANT_ID) }
                    )
                }
            }
        }

        // Salary Sheets & Excel Rate Sheets Quick Actions
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenSalarySheets)
                        .testTag("dashboard_salary_sheets_button")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TableChart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Salary Sheets",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Excel & PDF",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenRateSheets)
                        .testTag("dashboard_rate_sheets_button")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GridOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Rate Excel",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Site-wise rates",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Contractor All-in-One Quick Row: Advance | Challan | Site Profit
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenAdvances,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).testTag("dashboard_advances_button")
                ) {
                    Text("Advance", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onOpenChallan,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).testTag("dashboard_challan_button")
                ) {
                    Text("Challan", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onOpenProfit,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).testTag("dashboard_profit_button")
                ) {
                    Text("Site Profit", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Site-wise Payroll Shortcuts: Mandays | OT Days | Bank NEFT
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenMandaysUpload,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).testTag("dashboard_mandays_button")
                ) {
                    Text("Mandays", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onOpenOtDaysUpload,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).testTag("dashboard_otdays_button")
                ) {
                    Text("OT Days", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onOpenBankPayout,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).testTag("dashboard_bank_neft_button")
                ) {
                    Text("Bank NEFT", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // 2x2 KPI Bento Grid
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiCard(
                        title = "Active Crew",
                        value = summary.activeEmployees.toString(),
                        subtitle = "${summary.inactiveEmployees} inactive • ${summary.totalEmployees} total",
                        icon = Icons.Rounded.Groups,
                        accentColor = MaterialTheme.colorScheme.primary,
                        accentContainer = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f),
                        useMonoValue = true,
                        onClick = { onOpenEmployees(false) }
                    )
                    KpiCard(
                        title = "Month Payroll",
                        value = PayrollFormatters.formatInr(summary.currentMonthPayrollTotal),
                        subtitle = "${summary.currentMonthPaidCount} slips paid",
                        icon = Icons.Rounded.AccountBalanceWallet,
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        accentContainer = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.weight(1f),
                        useMonoValue = true,
                        onClick = onOpenSlips
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiCard(
                        title = "KYC Incomplete",
                        value = summary.kycPendingCount.toString(),
                        subtitle = if (summary.kycPendingCount == 0) "Active crew complete" else "Active crew due",
                        icon = Icons.Rounded.Badge,
                        accentColor = if (summary.kycPendingCount > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                        accentContainer = if (summary.kycPendingCount > 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.weight(1f),
                        useMonoValue = true,
                        onClick = { onOpenEmployees(true) }
                    )
                    KpiCard(
                        title = "Pending Slips",
                        value = summary.pendingSlipsCount.toString(),
                        subtitle = if (summary.pendingSlipsCount == 0) {
                            "All cleared"
                        } else if (summary.pendingSlipsTotal > 0.0) {
                            "${PayrollFormatters.formatInr(summary.pendingSlipsTotal)} due"
                        } else {
                            "Awaiting payout"
                        },
                        icon = Icons.Rounded.PendingActions,
                        accentColor = if (summary.pendingSlipsCount > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        accentContainer = if (summary.pendingSlipsCount > 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f),
                        useMonoValue = true,
                        onClick = onOpenSlips
                    )
                }
            }
        }

        // Active Crew by Site
        if (summary.siteBreakdown.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(
                        title = "Active Crew by Site",
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        summary.siteBreakdown.forEach { (site, count) ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .clickable { onOpenSite(site) }
                                    .testTag("dashboard_site_chip_${site.lowercase().replace(" ", "_")}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocationOn,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = site,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = count.toString(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Crew Readiness Card
        if (summary.activeEmployees > 0) {
            item {
                ActiveCrewReadinessCard(
                    activeTotal = summary.activeEmployees,
                    uanCount = summary.activeUanCount,
                    esiCount = summary.activeEsiCount,
                    dobDojCount = summary.activeDobDojCount,
                    mobileCount = summary.activeMobileCount,
                    onClick = { onOpenEmployees(true) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        // Recent Salary Slips
        item {
            SectionHeader(
                title = "Recent Salary Slips",
                actionLabel = if (summary.recentSlips.isNotEmpty()) "View all" else null,
                onActionClick = onOpenSlips,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        if (summary.recentSlips.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    EmptyStateView(
                        drawableRes = R.drawable.img_empty_slips,
                        title = "No salary slips yet",
                        description = if (summary.totalEmployees == 0) {
                            "Add crew one by one or import a PF / ESIC CSV right inside Add Crew."
                        } else {
                            "Generate your first PDF salary slip and share it directly via WhatsApp or Email."
                        },
                        actionLabel = if (summary.totalEmployees == 0) "Add Crew" else "Generate Salary Slip",
                        onActionClick = if (summary.totalEmployees == 0) onAddEmployee else onGenerateSlip,
                        actionTestTag = "dashboard_empty_cta"
                    )
                }
            }
        } else {
            items(summary.recentSlips, key = { it.id }) { slip ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clickable { onPreviewSlip(slip) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureAsPdf,
                                contentDescription = "Salary Slip PDF",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = slip.employeeName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = slip.periodLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PaymentStatusPill(status = slip.paymentStatusEnum)
                                FirmBadge(firmName = slip.firmName)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = PayrollFormatters.formatInr(slip.netPay),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(onClick = { onShareSlip(slip) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Share ${slip.employeeName} slip PDF",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FirmCountCard(
    name: String,
    code: String,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Apartment,
                    contentDescription = name,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = code,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$count crew",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ActiveCrewReadinessCard(
    activeTotal: Int,
    uanCount: Int,
    esiCount: Int,
    dobDojCount: Int,
    mobileCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val avgPct = remember(activeTotal, uanCount, esiCount, dobDojCount, mobileCount) {
        val denom = (activeTotal * 4).coerceAtLeast(1)
        (((uanCount + esiCount + dobDojCount + mobileCount) * 100f) / denom).toInt()
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .testTag("dashboard_readiness_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Crew Readiness",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "$avgPct% • $activeTotal active",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse readiness" else "Expand readiness",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.clickable(onClick = onClick),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReadinessProgressRow(label = "UAN Linked", count = uanCount, total = activeTotal)
                    ReadinessProgressRow(label = "ESIC IP", count = esiCount, total = activeTotal)
                    ReadinessProgressRow(label = "DOB & DOJ", count = dobDojCount, total = activeTotal)
                    ReadinessProgressRow(label = "Mobile No.", count = mobileCount, total = activeTotal)
                }
            }
        }
    }
}

@Composable
private fun ReadinessProgressRow(
    label: String,
    count: Int,
    total: Int
) {
    val safeTotal = total.coerceAtLeast(1)
    val fraction = (count.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
    val pct = (fraction * 100f).toInt()
    val barColor = when {
        pct >= 90 -> MaterialTheme.colorScheme.primary
        pct >= 60 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.secondary
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$count / $total ($pct%)",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        LinearProgressIndicator(
            progress = { fraction },
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp))
        )
    }
}

@Composable
private fun FirmSiteMatrixCard(
    rows: List<FirmSiteMatrixRow>,
    onCellClick: (firmId: String, site: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(true) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Active Crew Matrix",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "UES",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(38.dp)
                    )
                    Text(
                        text = "VES",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.width(38.dp)
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse matrix" else "Expand matrix",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rows.forEachIndexed { idx, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = row.site,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(end = 28.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (row.utilityCount > 0) 1f else 0.35f),
                                    modifier = Modifier
                                        .width(38.dp)
                                        .clickable { onCellClick(DefaultFirms.UTILITY_ID, row.site) }
                                ) {
                                    Text(
                                        text = row.utilityCount.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = if (row.vedantCount > 0) 1f else 0.35f),
                                    modifier = Modifier
                                        .width(38.dp)
                                        .clickable { onCellClick(DefaultFirms.VEDANT_ID, row.site) }
                                ) {
                                    Text(
                                        text = row.vedantCount.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        if (idx != rows.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerAlertsCard(
    celebrations: List<CelebrationAlert>,
    flaggedNotesCount: Int,
    onOpenEmployee: (String) -> Unit,
    onWishWhatsApp: (CelebrationAlert) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val totalAlerts = celebrations.size + (if (flaggedNotesCount > 0) 1 else 0)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Cake,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Alerts & Wishes ($totalAlerts)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse alerts" else "Expand alerts",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (flaggedNotesCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "$flaggedNotesCount active ${if (flaggedNotesCount == 1) "record has" else "records have"} notes flagged to verify",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    celebrations.forEach { alert ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenEmployee(alert.employee.id) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${alert.employee.fullName} — ${alert.type}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when (alert.daysAway) {
                                        0 -> "Today (${alert.displayDate})"
                                        1 -> "Tomorrow (${alert.displayDate})"
                                        else -> "In ${alert.daysAway} days (${alert.displayDate})"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (alert.employee.mobileNumber.filter { it.isDigit() }.length >= 10) {
                                IconButton(onClick = { onWishWhatsApp(alert) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Chat,
                                        contentDescription = "Wish ${alert.employee.fullName} on WhatsApp",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
