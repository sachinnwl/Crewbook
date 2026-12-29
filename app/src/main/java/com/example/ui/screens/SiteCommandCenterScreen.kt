package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AdvanceEntry
import com.example.data.model.AttendanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionConfig
import com.example.data.model.DefaultFirms
import com.example.data.model.Employee
import com.example.data.model.JobRequisition
import com.example.data.model.MonthlyBilling
import com.example.data.model.PayrollFormatters
import com.example.data.model.PpeIssue
import com.example.data.model.SalarySheetType
import com.example.data.model.SalarySlip
import com.example.data.model.SiteExpense
import com.example.ui.components.AffectedWorkersDialog
import com.example.ui.components.FirmBadge
import com.example.ui.components.ProgressRing
import com.example.ui.components.StatusDot
import com.example.ui.theme.JetBrainsMono
import com.example.util.AnomalyActionType
import com.example.util.AnomalySeverity
import com.example.util.AttendanceUploadMode
import com.example.util.PayrollAnomaly
import com.example.util.PayrollIntelligenceEngine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteCommandCenterScreen(
    firm: BusinessProfile,
    siteLocation: String,
    employees: List<Employee>,
    attendanceRecords: List<AttendanceEntry>,
    slips: List<SalarySlip>,
    deductionConfigs: List<DeductionConfig>,
    advances: List<AdvanceEntry>,
    monthlyBillings: List<MonthlyBilling>,
    siteExpenses: List<SiteExpense>,
    ppeIssues: List<PpeIssue>,
    jobRequisitions: List<JobRequisition>,
    onBack: () -> Unit,
    onOpenCrew: (firmId: String, site: String) -> Unit,
    onOpenRateSheets: (firmId: String, site: String, sheetType: SalarySheetType) -> Unit,
    onOpenAttendanceUpload: (firmId: String, site: String, monthYear: String, mode: AttendanceUploadMode) -> Unit,
    onOpenSalarySheets: (firmId: String, site: String) -> Unit,
    onOpenSlips: (firmId: String, site: String, monthYear: String) -> Unit,
    onOpenSlipGenerator: (firmId: String, site: String) -> Unit,
    onOpenBankPayout: (firmId: String, site: String, monthYear: String) -> Unit,
    onOpenAdvances: () -> Unit,
    onOpenSiteProfit: () -> Unit,
    onOpenPpeLog: () -> Unit,
    onOpenHiringBoard: () -> Unit,
    onOpenEmployee: (String) -> Unit
) {
    val context = LocalContext.current
    var monthYear by rememberSaveable { mutableStateOf(PayrollFormatters.currentMonthYear()) }
    var sheetTypeName by rememberSaveable { mutableStateOf(SalarySheetType.ACTUAL.name) }
    val sheetType = SalarySheetType.fromRaw(sheetTypeName)
    var inspectedAnomaly by remember { mutableStateOf<PayrollAnomaly?>(null) }

    val snapshot = remember(
        firm, siteLocation, monthYear, sheetType,
        employees, attendanceRecords, slips, deductionConfigs,
        advances, monthlyBillings, siteExpenses, ppeIssues, jobRequisitions
    ) {
        PayrollIntelligenceEngine.buildSiteSnapshot(
            firm = firm,
            siteLocation = siteLocation,
            monthYear = monthYear,
            sheetType = sheetType,
            employees = employees,
            attendanceRecords = attendanceRecords,
            slips = slips,
            deductionConfigs = deductionConfigs,
            advances = advances,
            monthlyBillings = monthlyBillings,
            siteExpenses = siteExpenses,
            ppeIssues = ppeIssues,
            jobRequisitions = jobRequisitions
        )
    }

    fun dispatchAnomaly(alert: PayrollAnomaly) {
        when (alert.actionType) {
            AnomalyActionType.OPEN_RATE_SHEETS -> onOpenRateSheets(firm.id, siteLocation, sheetType)
            AnomalyActionType.OPEN_MANDAYS_UPLOAD -> onOpenAttendanceUpload(firm.id, siteLocation, monthYear, AttendanceUploadMode.MANDAYS)
            AnomalyActionType.OPEN_OT_UPLOAD -> onOpenAttendanceUpload(firm.id, siteLocation, monthYear, AttendanceUploadMode.OT_DAYS)
            AnomalyActionType.OPEN_SALARY_SHEETS -> onOpenSalarySheets(firm.id, siteLocation)
            AnomalyActionType.OPEN_SLIPS -> onOpenSlips(firm.id, siteLocation, monthYear)
            AnomalyActionType.OPEN_BANK_PAYOUT -> onOpenBankPayout(firm.id, siteLocation, monthYear)
            AnomalyActionType.OPEN_EMPLOYEES -> onOpenCrew(firm.id, siteLocation)
            AnomalyActionType.OPEN_ADVANCES -> onOpenAdvances()
            AnomalyActionType.OPEN_SITE_PROFIT -> onOpenSiteProfit()
            AnomalyActionType.OPEN_PPE_LOG -> onOpenPpeLog()
            AnomalyActionType.OPEN_HIRING_BOARD -> onOpenHiringBoard()
            AnomalyActionType.OPEN_SITE_COMMAND -> Unit
            AnomalyActionType.OPEN_LIFECYCLE -> Unit
            AnomalyActionType.OPEN_RA_BILLS -> onOpenSiteProfit()
            AnomalyActionType.OPEN_COMPLIANCE -> Unit
            AnomalyActionType.OPEN_INCIDENTS -> Unit
            AnomalyActionType.SYNC_SKILL_RATES -> onOpenCrew(firm.id, siteLocation)
        }
    }

    fun shareSiteReport() {
        val monthLbl = PayrollFormatters.monthLabelFromKey(monthYear)
        val report = buildString {
            appendLine("*${firm.companyName}*")
            appendLine("Site Command Report — *$siteLocation*")
            appendLine("Period: $monthLbl (${sheetType.shortLabel})")
            appendLine("──────────────────")
            appendLine("Active Crew: ${snapshot.activeCrew}")
            appendLine("Mandays Entered: ${snapshot.mandaysFilled}/${snapshot.activeCrew} (${PayrollFormatters.formatNumber(snapshot.totalMandays)} days)")
            appendLine("OT Workers: ${snapshot.otWorkersCount} (${PayrollFormatters.formatNumber(snapshot.totalOtDays)} OT days)")
            appendLine("Est. Wages (Gross): ${PayrollFormatters.formatInr(snapshot.estimatedWages)}")
            appendLine("Est. Net Payable: ${PayrollFormatters.formatInr(snapshot.estimatedNetPay)}")
            appendLine("Slips Generated: ${snapshot.slipsGeneratedCount} (${snapshot.slipsPaidCount} paid, ${snapshot.slipsPendingCount} pending)")
            if (snapshot.clientBillAmount > 0.0) {
                appendLine("Client RA Bill: ${PayrollFormatters.formatInr(snapshot.clientBillAmount)}")
                appendLine("Site Expenses: ${PayrollFormatters.formatInr(snapshot.siteExpensesTotal)}")
                appendLine("*Net Profit: ${PayrollFormatters.formatInr(snapshot.netProfit)}*")
            }
            if (snapshot.advanceOutstanding > 0.0) {
                appendLine("Advance Outstanding: ${PayrollFormatters.formatInr(snapshot.advanceOutstanding)}")
            }
            if (snapshot.anomalies.isNotEmpty()) {
                appendLine("Alerts: ${snapshot.anomalies.count { it.severity == AnomalySeverity.CRITICAL }} critical, ${snapshot.anomalies.count { it.severity == AnomalySeverity.WARNING }} review")
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${DefaultFirms.shortLabelFor(firm)} — $siteLocation Report ($monthLbl)")
            putExtra(Intent.EXTRA_TEXT, report)
        }
        context.startActivity(Intent.createChooser(intent, "Share Site Report"))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FirmBadge(firmName = firm.companyName)
                            Text(
                                text = siteLocation,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "Site Command Center",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("site_cmd_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { shareSiteReport() },
                        modifier = Modifier.testTag("site_cmd_share_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share site report")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1040.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            // Month & Sheet Type Selector
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { monthYear = PayrollFormatters.shiftMonthKey(monthYear, -1) },
                                modifier = Modifier.testTag("site_cmd_prev_month")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous month")
                            }
                            Text(
                                text = PayrollFormatters.monthLabelFromKey(monthYear),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = { monthYear = PayrollFormatters.shiftMonthKey(monthYear, 1) },
                                modifier = Modifier.testTag("site_cmd_next_month")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next month")
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = sheetType == SalarySheetType.ACTUAL,
                            onClick = { sheetTypeName = SalarySheetType.ACTUAL.name },
                            label = { Text("Actual", maxLines = 1) },
                            modifier = Modifier.testTag("site_cmd_type_actual")
                        )
                        FilterChip(
                            selected = sheetType == SalarySheetType.COMPLIANCE,
                            onClick = { sheetTypeName = SalarySheetType.COMPLIANCE.name },
                            label = { Text("Comp.", maxLines = 1) },
                            modifier = Modifier.testTag("site_cmd_type_comp")
                        )
                    }
                }
            }

            // 3 Progress Rings Readiness Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "PAYROLL CLOSE READINESS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${snapshot.activeCrew} active • ${snapshot.ratesConfiguredCount}/${snapshot.activeCrew} rates set",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (snapshot.overallCloseProgress >= 0.99f) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                }
                            ) {
                                Text(
                                    text = "${(snapshot.overallCloseProgress * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Bold,
                                    color = if (snapshot.overallCloseProgress >= 0.99f) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            ProgressRing(
                                progress = snapshot.attendanceProgress,
                                size = 72.dp,
                                strokeWidth = 6.dp,
                                activeColor = if (snapshot.attendanceProgress >= 1f) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                centerText = "${snapshot.mandaysFilled}/${snapshot.activeCrew}",
                                subtitle = "Mandays"
                            )
                            ProgressRing(
                                progress = snapshot.slipsProgress,
                                size = 72.dp,
                                strokeWidth = 6.dp,
                                activeColor = if (snapshot.slipsProgress >= 1f) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                                centerText = "${snapshot.slipsGeneratedCount}/${snapshot.activeCrew}",
                                subtitle = "Slips"
                            )
                            ProgressRing(
                                progress = snapshot.paidProgress,
                                size = 72.dp,
                                strokeWidth = 6.dp,
                                activeColor = if (snapshot.paidProgress >= 1f && snapshot.slipsGeneratedCount > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                centerText = "${snapshot.slipsPaidCount}/${snapshot.slipsGeneratedCount}",
                                subtitle = "Paid"
                            )
                        }
                    }
                }
            }

            // Site Financials & Net Profit Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                            Text(
                                text = "Site Financials",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (snapshot.clientBillAmount > 0.0) {
                                    "Profit ${PayrollFormatters.formatInr(snapshot.netProfit)}"
                                } else {
                                    "Bill pending"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    snapshot.clientBillAmount <= 0.0 -> MaterialTheme.colorScheme.secondary
                                    snapshot.netProfit >= 0.0 -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.error
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MiniStatTile(
                                label = "Est. Net Wages",
                                value = PayrollFormatters.formatInr(snapshot.estimatedNetPay),
                                modifier = Modifier.weight(1f)
                            )
                            MiniStatTile(
                                label = "Client RA Bill",
                                value = if (snapshot.clientBillAmount > 0.0) PayrollFormatters.formatInr(snapshot.clientBillAmount) else "—",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MiniStatTile(
                                label = "Advance Open",
                                value = PayrollFormatters.formatInr(snapshot.advanceOutstanding),
                                modifier = Modifier.weight(1f)
                            )
                            MiniStatTile(
                                label = "Site Expenses",
                                value = PayrollFormatters.formatInr(snapshot.siteExpensesTotal),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            OpsPill(label = "Bank Ready", value = snapshot.bankReadyCount.toString(), color = MaterialTheme.colorScheme.tertiary)
                            OpsPill(label = "Missing IFSC", value = snapshot.bankMissingCount.toString(), color = if (snapshot.bankMissingCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                            OpsPill(label = "PPE Out", value = snapshot.unreturnedPpeCount.toString(), color = MaterialTheme.colorScheme.secondary)
                            OpsPill(label = "Open Seats", value = snapshot.openHiringSeats.toString(), color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // 3x3 Site Quick Actions Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Quick Site Actions",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val actions = listOf(
                        SiteQuickAction("Mandays", Icons.Rounded.CalendarMonth, "site_act_mandays") {
                            onOpenAttendanceUpload(firm.id, siteLocation, monthYear, AttendanceUploadMode.MANDAYS)
                        },
                        SiteQuickAction("OT Days", Icons.Rounded.MoreTime, "site_act_ot") {
                            onOpenAttendanceUpload(firm.id, siteLocation, monthYear, AttendanceUploadMode.OT_DAYS)
                        },
                        SiteQuickAction("Rate Sync", Icons.Rounded.Sync, "site_act_rates") {
                            onOpenRateSheets(firm.id, siteLocation, sheetType)
                        },
                        SiteQuickAction("Salary Sheet", Icons.Rounded.TableChart, "site_act_sheet") {
                            onOpenSalarySheets(firm.id, siteLocation)
                        },
                        SiteQuickAction("Slip Gen", Icons.Rounded.ReceiptLong, "site_act_slipgen") {
                            onOpenSlipGenerator(firm.id, siteLocation)
                        },
                        SiteQuickAction("Bank NEFT", Icons.Rounded.AccountBalance, "site_act_bank") {
                            onOpenBankPayout(firm.id, siteLocation, monthYear)
                        },
                        SiteQuickAction("Advance", Icons.Rounded.AccountBalanceWallet, "site_act_advance") {
                            onOpenAdvances()
                        },
                        SiteQuickAction("Site Profit", Icons.Rounded.TrendingUp, "site_act_profit") {
                            onOpenSiteProfit()
                        },
                        SiteQuickAction("PPE Log", Icons.Rounded.HealthAndSafety, "site_act_ppe") {
                            onOpenPpeLog()
                        }
                    )
                    actions.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { act ->
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(68.dp)
                                        .testTag(act.tag),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    onClick = act.onClick
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 6.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = act.icon,
                                            contentDescription = act.label,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = act.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            textAlign = TextAlign.Center,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Site-Scoped Anomalies
            item {
                Column(
                    modifier = Modifier.animateContentSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Site Attention (${snapshot.anomalies.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (snapshot.anomalies.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                                Text(
                                    text = "$siteLocation looks clean for ${PayrollFormatters.monthLabelFromKey(monthYear)}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    } else {
                        snapshot.anomalies.forEach { alert ->
                            val dotColor = when (alert.severity) {
                                AnomalySeverity.CRITICAL -> MaterialTheme.colorScheme.error
                                AnomalySeverity.WARNING -> MaterialTheme.colorScheme.secondary
                                AnomalySeverity.INFO -> MaterialTheme.colorScheme.primary
                            }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (alert.affectedWorkers.isNotEmpty()) {
                                            inspectedAnomaly = alert
                                        } else {
                                            dispatchAnomaly(alert)
                                        }
                                    },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    StatusDot(color = dotColor, size = 9.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = alert.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (alert.affectedWorkers.isNotEmpty()) {
                                                "Tap to view ${alert.affectedWorkers.size} worker${if (alert.affectedWorkers.size == 1) "" else "s"} • ${alert.subtitle}"
                                            } else alert.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(onClick = { dispatchAnomaly(alert) }) {
                                        Text(alert.actionLabel, maxLines = 1, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Site Crew Preview
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Site Crew (${snapshot.activeEmployees.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { onOpenCrew(firm.id, siteLocation) }) {
                        Text("Open Full Crew")
                    }
                }
            }

            items(snapshot.activeEmployees.take(8), key = { it.id }) { emp ->
                val rate = emp.dailyRateFor(sheetType)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenEmployee(emp.id) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = emp.fullName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = listOfNotNull(
                                    emp.empCode.takeIf { it.isNotBlank() },
                                    emp.designation.takeIf { it.isNotBlank() }
                                ).joinToString(" • ").ifBlank { "Worker" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = if (rate > 0.0) "${PayrollFormatters.formatInr(rate)}/d" else "No rate",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = if (rate > 0.0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
        }
    }

    inspectedAnomaly?.let { alert ->
        AffectedWorkersDialog(
            anomaly = alert,
            onDismiss = { inspectedAnomaly = null },
            onOpenWorker = { empId ->
                inspectedAnomaly = null
                onOpenEmployee(empId)
            },
            onOpenActionTool = {
                inspectedAnomaly = null
                dispatchAnomaly(alert)
            }
        )
    }
}

private data class SiteQuickAction(
    val label: String,
    val icon: ImageVector,
    val tag: String,
    val onClick: () -> Unit
)

@Composable
private fun MiniStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OpsPill(
    label: String,
    value: String,
    color: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
