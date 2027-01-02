package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.roundToLong
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AdvanceEntry
import com.example.data.model.AttendanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionConfig
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.EmploymentStatus
import com.example.data.model.MonthlyBilling
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySheetType
import com.example.data.model.ComplianceWageBreakup
import com.example.data.model.SalarySlip
import com.example.data.model.SkillLevel
import com.example.ui.components.BillingSummaryCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FirmSwitcherBar
import com.example.ui.components.SegmentedViewToggle
import com.example.ui.components.SiteSwitcherBar
import com.example.ui.components.StatusPill
import com.example.ui.components.matchesEmployeeQuery
import com.example.ui.theme.JetBrainsMono
import com.example.util.AttendanceUploadMode
import com.example.util.PayrollCalculator
import com.example.util.SalarySheetRow
import com.example.util.SalarySheetTotals

@Composable
fun SalarySheetsScreen(
    firms: List<BusinessProfile>,
    selectedFirmId: String,
    selectedSite: String,
    employees: List<Employee>,
    attendanceRecords: List<AttendanceEntry>,
    deductionConfigs: List<DeductionConfig>,
    monthlyBillings: List<MonthlyBilling>,
    advances: List<AdvanceEntry> = emptyList(),
    slips: List<SalarySlip> = emptyList(),
    empCompBreakups: Map<String, ComplianceWageBreakup> = emptyMap(),
    skillLevels: List<SkillLevel> = emptyList(),
    isSaving: Boolean,
    onSelectFirm: (String) -> Unit,
    onSelectSite: (String) -> Unit,
    onAddSite: (BusinessProfile, String) -> Unit,
    onOpenDeductions: (firmId: String, sheetType: SalarySheetType) -> Unit,
    onOpenRateSheets: (firmId: String, site: String, sheetType: SalarySheetType) -> Unit,
    onOpenAttendanceUpload: (firmId: String, site: String, monthYear: String, mode: AttendanceUploadMode) -> Unit = { _, _, _, _ -> },
    onOpenAdvances: () -> Unit = {},
    onOpenChallan: () -> Unit = {},
    onOpenProfit: () -> Unit = {},
    onSaveAttendance: (List<AttendanceEntry>) -> Unit,
    onSaveBilling: (MonthlyBilling) -> Unit,
    onExportExcel: (firm: BusinessProfile, siteLabel: String, monthYear: String, sheetType: SalarySheetType, rows: List<SalarySheetRow>, totals: SalarySheetTotals, serviceChargePercent: Double, clientBillAmount: Double) -> Unit,
    onExportPdf: (firm: BusinessProfile, siteLabel: String, monthYear: String, sheetType: SalarySheetType, rows: List<SalarySheetRow>, totals: SalarySheetTotals, serviceChargePercent: Double, clientBillAmount: Double) -> Unit,
    isTableMode: Boolean = true,
    onTableModeChange: (Boolean) -> Unit = {},
    onGenerateSlips: (monthYear: String, rows: List<SalarySheetRow>, attendanceToSave: List<AttendanceEntry>) -> Unit,
    onCreateInvoiceFromSheet: (firm: BusinessProfile, siteLabel: String, monthYear: String, sheetType: SalarySheetType, rows: List<SalarySheetRow>, totals: SalarySheetTotals, serviceChargePercent: Double) -> Unit = { _, _, _, _, _, _, _ -> }
) {
    val context = LocalContext.current
    // Salary sheets always operate on a single firm for clean accounting
    val effectiveFirmId = if (selectedFirmId == DefaultFirms.ALL_FIRMS_ID) {
        DefaultFirms.UTILITY_ID
    } else selectedFirmId
    val activeFirm = firms.firstOrNull { it.id == effectiveFirmId } ?: DefaultFirms.list.first()

    val monthOptions = remember { PayrollFormatters.recentMonthOptions(18) }
    var selectedMonth by rememberSaveable { mutableStateOf(PayrollFormatters.currentMonthYear()) }
    var showMonthMenu by remember { mutableStateOf(false) }

    var sheetTypeName by rememberSaveable { mutableStateOf(SalarySheetType.ACTUAL.name) }
    val sheetType = SalarySheetType.fromRaw(sheetTypeName)
    var rowFilter by remember { mutableStateOf("ALL") } // ALL, NO_RATE, MISSING, OT, ADV
    var searchQuery by remember { mutableStateOf("") }
    var expandedEmpId by remember { mutableStateOf<String?>(null) }
    var showAddSiteDialog by remember { mutableStateOf(false) }
    var newSiteName by remember { mutableStateOf("") }
    var showFillAllDialog by remember { mutableStateOf(false) }
    var fillPresentText by remember { mutableStateOf("26") }
    var fillWorkingText by remember { mutableStateOf("26") }

    val availableSites = remember(activeFirm, employees) {
        DefaultSites.sitesForFirm(activeFirm, employees)
    }

    val targetEmployees = remember(employees, effectiveFirmId, selectedSite) {
        employees.filter { emp ->
            emp.statusEnum != EmploymentStatus.INACTIVE &&
                emp.firmId == effectiveFirmId &&
                (selectedSite == DefaultSites.ALL_SITES || emp.siteLocation.equals(selectedSite, ignoreCase = true))
        }.sortedWith(
            compareBy(
                { it.siteLocation.ifBlank { "ZZZ" }.lowercase() },
                { it.fullName.lowercase() }
            )
        )
    }

    val prevMonthKey = remember(selectedMonth) { PayrollFormatters.previousMonthKey(selectedMonth) }
    val prevCarryByEmp = remember(attendanceRecords, prevMonthKey) {
        attendanceRecords
            .filter { it.monthYear == prevMonthKey && it.advanceCarryForward > 0.0 }
            .associate { it.employeeId to it.advanceCarryForward }
    }
    val pendingPullCount = targetEmployees.count { emp -> (prevCarryByEmp[emp.id] ?: 0.0) > 0.0 }

    val savedByEmp = remember(attendanceRecords, selectedMonth) {
        attendanceRecords.filter { it.monthYear == selectedMonth }.associateBy { it.employeeId }
    }

    // Local draft edits per (month, employee) so typing is instant and zero-lag
    val drafts = remember(selectedMonth) { mutableStateMapOf<String, AttendanceEntry>() }

    fun entryFor(emp: Employee): AttendanceEntry =
        drafts[emp.id] ?: savedByEmp[emp.id] ?: AttendanceEntry(
            id = AttendanceEntry.docIdFor(selectedMonth, emp.id),
            firmId = emp.firmId,
            firmName = emp.firmName,
            siteLocation = emp.siteLocation,
            employeeId = emp.id,
            employeeName = emp.fullName,
            empCode = emp.empCode,
            monthYear = selectedMonth,
            totalWorkingDays = 26.0,
            presentDays = 0.0,
            otDays = 0.0,
            otHours = 0.0
        )

    fun updateDraft(emp: Employee, transform: (AttendanceEntry) -> AttendanceEntry) {
        val current = entryFor(emp)
        drafts[emp.id] = transform(current).copy(
            firmId = emp.firmId,
            firmName = emp.firmName,
            siteLocation = emp.siteLocation,
            employeeName = emp.fullName,
            empCode = emp.empCode
        )
    }

    val activeConfig = remember(deductionConfigs, effectiveFirmId, sheetType) {
        val docId = DeductionConfig.docIdFor(effectiveFirmId, sheetType)
        deductionConfigs.firstOrNull { it.id == docId } ?: DeductionConfig.defaultFor(effectiveFirmId, sheetType)
    }

    val advanceBalances = remember(advances) {
        PayrollCalculator.advanceBalancesByEmployee(advances)
    }

    fun breakupFor(emp: Employee): ComplianceWageBreakup? {
        empCompBreakups[emp.id]?.takeIf { it.isConfigured }?.let { return it }
        if (emp.skillLevelId.isNotBlank()) {
            skillLevels.firstOrNull { it.id == emp.skillLevelId }?.complianceBreakup
                ?.takeIf { it.isConfigured }?.let { return it }
        }
        return null
    }

    val computedRows = targetEmployees.map { emp ->
        PayrollCalculator.calculateRow(
            employee = emp,
            attendance = entryFor(emp),
            config = activeConfig,
            sheetType = sheetType,
            monthYear = selectedMonth,
            pendingAdvanceBalance = advanceBalances[emp.id] ?: 0.0,
            complianceBreakup = if (sheetType == SalarySheetType.COMPLIANCE) breakupFor(emp) else null
        )
    }
    val totals = PayrollCalculator.calculateTotals(computedRows)
    val isCompliance = sheetType == SalarySheetType.COMPLIANCE
    val otherSheetType = if (isCompliance) SalarySheetType.ACTUAL else SalarySheetType.COMPLIANCE
    val otherConfig = remember(deductionConfigs, effectiveFirmId, otherSheetType) {
        val docId = DeductionConfig.docIdFor(effectiveFirmId, otherSheetType)
        deductionConfigs.firstOrNull { it.id == docId } ?: DeductionConfig.defaultFor(effectiveFirmId, otherSheetType)
    }
    val otherTotals = PayrollCalculator.calculateTotals(
        targetEmployees.map { emp ->
            PayrollCalculator.calculateRow(
                employee = emp,
                attendance = entryFor(emp),
                config = otherConfig,
                sheetType = otherSheetType,
                monthYear = selectedMonth,
                pendingAdvanceBalance = advanceBalances[emp.id] ?: 0.0,
                complianceBreakup = if (otherSheetType == SalarySheetType.COMPLIANCE) breakupFor(emp) else null
            )
        }
    )
    val actualNetTotal = if (isCompliance) otherTotals.totalNetPay else totals.totalNetPay
    val complianceNetTotal = if (isCompliance) totals.totalNetPay else otherTotals.totalNetPay
    val mandaysFilledCount = computedRows.count { it.presentDays > 0.0 }
    val otFilledCount = computedRows.count { it.otDays > 0.0 || it.otHours > 0.0 }
    val missingDaysCount = computedRows.count { it.presentDays <= 0.0 }
    val noRateCount = computedRows.count { it.dailyRate <= 0.0 }
    val existingSlipsCount = remember(slips, effectiveFirmId, selectedSite, selectedMonth, sheetType) {
        slips.count { s ->
            s.firmId == effectiveFirmId &&
                s.monthYear == selectedMonth &&
                s.sheetTypeEnum == sheetType &&
                (selectedSite == DefaultSites.ALL_SITES || s.siteLocation.equals(selectedSite, ignoreCase = true))
        }
    }
    val visibleRows = remember(computedRows, rowFilter, searchQuery) {
        val byFilter = when (rowFilter) {
            "NO_RATE" -> computedRows.filter { it.dailyRate <= 0.0 }
            "MISSING" -> computedRows.filter { it.presentDays <= 0.0 }
            "OT" -> computedRows.filter { it.otDays > 0.0 || it.otHours > 0.0 }
            "ADV" -> computedRows.filter { it.advanceDeduction > 0.0 || it.advanceCarryForward > 0.0 }
            else -> computedRows
        }
        if (searchQuery.isBlank()) byFilter else byFilter.filter { matchesEmployeeQuery(it.employee, searchQuery) }
    }
    val siteLabel = if (selectedSite == DefaultSites.ALL_SITES) "All Sites" else selectedSite

    val billingDocId = MonthlyBilling.docIdFor(effectiveFirmId, selectedSite, selectedMonth)
    val savedBilling = remember(monthlyBillings, billingDocId) {
        monthlyBillings.firstOrNull { it.id == billingDocId }
    }
    val defaultServicePct = savedBilling?.serviceChargePercent
        ?: if (selectedSite.equals("Birlanu", ignoreCase = true)) 8.0 else activeConfig.serviceChargePercent
    var serviceChargePctDraft by remember(billingDocId, savedBilling, activeConfig.serviceChargePercent) {
        mutableStateOf(defaultServicePct)
    }
    var clientBillDraft by remember(billingDocId, savedBilling) {
        mutableStateOf(savedBilling?.clientBillAmount ?: 0.0)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Firm switcher (selects active firm directly)
            item {
                FirmSwitcherBar(
                    firms = firms,
                    selectedFirmId = effectiveFirmId,
                    onSelectFirm = onSelectFirm
                )
            }

            // Site switcher (Everest, Birlanu, custom sites)
            item {
                SiteSwitcherBar(
                    sites = availableSites,
                    selectedSite = selectedSite,
                    onSelectSite = onSelectSite,
                    onAddSiteClick = { showAddSiteDialog = true }
                )
            }

            // Month + Sheet Type Card
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showMonthMenu = true },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(PayrollFormatters.monthLabelFromKey(selectedMonth), maxLines = 1)
                            }
                            DropdownMenu(expanded = showMonthMenu, onDismissRequest = { showMonthMenu = false }) {
                                monthOptions.forEach { (key, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = { selectedMonth = key; showMonthMenu = false }
                                    )
                                }
                            }

                            TextButton(onClick = { showFillAllDialog = true }) {
                                Text("Fill Days")
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth().testTag("salary_rates_carry_forward_pill")
                        ) {
                            Text(
                                text = "Rates carried forward automatically — enter Mandays & OT Days only",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        // Strictly separated Actual vs Compliance Salary Sheets (Mandays & OT synced!)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SalarySheetType.entries.forEach { type ->
                                val selected = sheetType == type
                                val activeContainer = if (type == SalarySheetType.COMPLIANCE) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                }
                                val activeContent = if (type == SalarySheetType.COMPLIANCE) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) activeContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) activeContent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { sheetTypeName = type.name }
                                        .testTag("sheet_type_${type.name.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = if (type == SalarySheetType.ACTUAL) "Actual Sheet" else "Compliance Sheet",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) activeContent else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = if (type == SalarySheetType.ACTUAL) "Direct Payout" else "PF / ESIC / Statutory",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) activeContent.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = PayrollFormatters.formatInr(if (type == SalarySheetType.ACTUAL) actualNetTotal else complianceNetTotal),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) activeContent else MaterialTheme.colorScheme.primary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Mandays & OT stay synced across both sheets • Only daily/OT rates & statutory rules differ.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Separate Actual vs Compliance Rate Uploaders + Statutory Rules
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onOpenRateSheets(effectiveFirmId, selectedSite, SalarySheetType.ACTUAL) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("sheets_open_actual_rates_button")
                            ) {
                                Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Actual Rates", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onOpenRateSheets(effectiveFirmId, selectedSite, SalarySheetType.COMPLIANCE) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("sheets_open_compliance_rates_button")
                            ) {
                                Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Comp. Rates", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onOpenDeductions(effectiveFirmId, sheetType) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(48.dp)
                                    .testTag("sheets_open_statutory_rules_button")
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Rules", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }

                        // Separate Mandays & OT Days Excel/CSV upload buttons (pre-fills firm, site & month)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onOpenAttendanceUpload(
                                        effectiveFirmId,
                                        selectedSite,
                                        selectedMonth,
                                        AttendanceUploadMode.MANDAYS
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("sheets_upload_mandays_button")
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Mandays Upload", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    onOpenAttendanceUpload(
                                        effectiveFirmId,
                                        selectedSite,
                                        selectedMonth,
                                        AttendanceUploadMode.OT_DAYS
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("sheets_upload_otdays_button")
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("OT Days Upload", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }

                        // Live Site-wise Readiness Strip
                        if (targetEmployees.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (missingDaysCount == 0) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "$siteLabel • $mandaysFilledCount/${targetEmployees.size} Mandays • $otFilledCount OT • $existingSlipsCount ${sheetType.shortLabel} slips",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = if (missingDaysCount == 0) MaterialTheme.colorScheme.onTertiaryContainer
                                    else MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        // Compact contractor tools row (Advance, Challan, Net Profit)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = onOpenAdvances,
                                label = { Text("Advance", maxLines = 1) },
                                modifier = Modifier.weight(1f).testTag("sheets_open_advances_chip")
                            )
                            FilterChip(
                                selected = false,
                                onClick = onOpenChallan,
                                label = { Text("Challan", maxLines = 1) },
                                modifier = Modifier.weight(1f).testTag("sheets_open_challan_chip")
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    onCreateInvoiceFromSheet(
                                        activeFirm, siteLabel, selectedMonth, sheetType,
                                        computedRows, totals, serviceChargePctDraft
                                    )
                                },
                                label = { Text("Bill Client", maxLines = 1) },
                                modifier = Modifier.weight(1f).testTag("sheets_bill_client_chip")
                            )
                        }

                        if (pendingPullCount > 0) {
                            TextButton(
                                onClick = {
                                    targetEmployees.forEach { emp ->
                                        val carried = prevCarryByEmp[emp.id] ?: 0.0
                                        if (carried > 0.0) {
                                            updateDraft(emp) { cur ->
                                                if (isCompliance) cur.copy(complianceAdvance = carried)
                                                else cur.copy(actualAdvance = carried)
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("pull_prev_advances_button")
                            ) {
                                Text("Pull $pendingPullCount advance(s) carried from ${PayrollFormatters.monthLabelFromKey(prevMonthKey)}")
                            }
                        }

                        // Active Deduction Rule Summary
                        val ruleHint = buildList {
                            if (activeConfig.pfEnabled) add("PF ${PayrollFormatters.formatNumber(activeConfig.pfPercent)}%/${PayrollFormatters.formatNumber(activeConfig.pfEmployerPercent)}% (cap ₹${(activeConfig.pfWageCap / 1000).toInt()}k)")
                            if (activeConfig.esicEnabled) add("ESIC ${PayrollFormatters.formatNumber(activeConfig.esicPercent)}%")
                            if (activeConfig.ptrcEnabled) add("PTRC MH")
                            if (activeConfig.mlwfEnabled) add(if (PayrollCalculator.isMlwfMonth(selectedMonth)) "MLWF ₹${activeConfig.mlwfEmployeeAmount.toInt()}" else "MLWF Jun/Dec")
                            if (serviceChargePctDraft > 0.0) add("Svc ${PayrollFormatters.formatNumber(serviceChargePctDraft)}%")
                        }.joinToString(" • ").ifEmpty { "No statutory deductions enabled on ${sheetType.shortLabel}" }
                        Text(
                            text = ruleHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Export Actions Row
            if (targetEmployees.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onExportExcel(
                                    activeFirm, siteLabel, selectedMonth, sheetType,
                                    computedRows, totals, serviceChargePctDraft, clientBillDraft
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_sheet_excel_button")
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Excel", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                onExportPdf(
                                    activeFirm, siteLabel, selectedMonth, sheetType,
                                    computedRows, totals, serviceChargePctDraft, clientBillDraft
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_sheet_pdf_button")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                val summaryText = buildString {
                                    appendLine("*${activeFirm.companyName}*")
                                    appendLine("${sheetType.label} Summary • $siteLabel")
                                    appendLine("Month: ${PayrollFormatters.monthLabelFromKey(selectedMonth)}")
                                    appendLine("──────────────────")
                                    appendLine("Crew Count: ${totals.employeeCount}")
                                    appendLine("Mandays Filled: $mandaysFilledCount/${targetEmployees.size}")
                                    appendLine("Total OT Days: ${PayrollFormatters.formatNumber(computedRows.sumOf { it.otDays }, 2)}")
                                    appendLine("Gross Wages: ${PayrollFormatters.formatInr(totals.totalGross)}")
                                    appendLine("Deductions: ${PayrollFormatters.formatInr(totals.totalDeductions)}")
                                    appendLine("*Net Payable: ${PayrollFormatters.formatInr(totals.totalNetPay)}*")
                                    if (serviceChargePctDraft > 0.0) {
                                        appendLine("Service Charge: ${PayrollFormatters.formatNumber(serviceChargePctDraft)}%")
                                    }
                                    if (clientBillDraft > 0.0) {
                                        appendLine("Client Bill: ${PayrollFormatters.formatInr(clientBillDraft)}")
                                    }
                                }
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "${DefaultFirms.shortLabelFor(activeFirm)} $siteLabel Salary Summary")
                                    putExtra(Intent.EXTRA_TEXT, summaryText)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Site Summary"))
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_sheet_summary_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Summary", maxLines = 1)
                        }
                    }
                }

                // Live Contractor Service Charge & Profit Tracker Card
                item {
                    BillingSummaryCard(
                        siteLabel = siteLabel,
                        totalGross = totals.totalGross,
                        totalCarryForward = totals.totalCarryForward,
                        serviceChargePercent = serviceChargePctDraft,
                        clientBillAmount = clientBillDraft,
                        isSaving = isSaving,
                        onServiceChargeChange = { serviceChargePctDraft = it },
                        onClientBillChange = { clientBillDraft = it },
                        onSaveBilling = {
                            onSaveBilling(
                                MonthlyBilling(
                                    id = billingDocId,
                                    firmId = effectiveFirmId,
                                    siteLocation = selectedSite,
                                    monthYear = selectedMonth,
                                    serviceChargePercent = serviceChargePctDraft,
                                    clientBillAmount = clientBillDraft
                                )
                            )
                        }
                    )
                }
            }

            if (targetEmployees.isEmpty()) {
                item {
                    EmptyStateView(
                        drawableRes = R.drawable.img_empty_crew,
                        title = "No employees for $siteLabel",
                        description = "Import your PF/ESIC ECR into ${DefaultFirms.shortLabelFor(activeFirm)} or assign employees to this site.",
                        actionLabel = "Open Rate Sheets",
                        onActionClick = { onOpenRateSheets(effectiveFirmId, selectedSite, sheetType) }
                    )
                }
            } else {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search crew in sheet…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .testTag("sheet_search_input")
                    )
                }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "ALL" to "All (${computedRows.size})",
                                "NO_RATE" to "No Rate ($noRateCount)",
                                "MISSING" to "Missing ($missingDaysCount)",
                                "OT" to "OT ($otFilledCount)",
                                "ADV" to "Adv (${computedRows.count { it.advanceDeduction > 0.0 || it.advanceCarryForward > 0.0 }})"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = rowFilter == key,
                                    onClick = { rowFilter = key },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.testTag("sheet_filter_${key.lowercase()}")
                                )
                            }
                        }
                        SegmentedViewToggle(
                            isTableMode = isTableMode,
                            onToggle = onTableModeChange,
                            testTagPrefix = "sheets_view"
                        )
                    }
                }
                if (isTableMode) {
                    item { SheetLedgerHeader() }
                    items(visibleRows.size, key = { visibleRows[it].employee.id }) { idx ->
                        val row = visibleRows[idx]
                        val hoursPerDay = activeConfig.hoursPerDay.coerceIn(1.0, 24.0)
                        val isExpanded = expandedEmpId == row.employee.id
                        SheetLedgerRow(
                            row = row,
                            index = idx,
                            expanded = isExpanded,
                            onToggleExpand = {
                                expandedEmpId = if (isExpanded) null else row.employee.id
                            },
                            onChangePresent = { valNum ->
                                updateDraft(row.employee) { it.copy(presentDays = valNum.coerceIn(0.0, 31.0)) }
                            },
                            onChangeOtDays = { valNum ->
                                val days = valNum.coerceIn(0.0, 31.0)
                                val hrs = ((days * hoursPerDay) * 100.0).roundToLong() / 100.0
                                updateDraft(row.employee) { it.copy(otDays = days, otHours = hrs) }
                            },
                            onChangeAdvance = { valNum ->
                                updateDraft(row.employee) {
                                    if (isCompliance) it.copy(complianceAdvance = valNum.coerceAtLeast(0.0))
                                    else it.copy(actualAdvance = valNum.coerceAtLeast(0.0))
                                }
                            },
                            onChangeOther = { valNum ->
                                updateDraft(row.employee) {
                                    if (isCompliance) it.copy(complianceOtherDeduction = valNum.coerceAtLeast(0.0))
                                    else it.copy(actualOtherDeduction = valNum.coerceAtLeast(0.0))
                                }
                            }
                        )
                    }
                } else {
                    items(visibleRows, key = { it.employee.id }) { row ->
                        val hoursPerDay = activeConfig.hoursPerDay.coerceIn(1.0, 24.0)
                        AttendanceSalaryCard(
                            row = row,
                            isCompliance = isCompliance,
                            hoursPerDay = hoursPerDay,
                            prevCarryForward = prevCarryByEmp[row.employee.id] ?: 0.0,
                            onChangePresent = { valNum ->
                                updateDraft(row.employee) { it.copy(presentDays = valNum.coerceIn(0.0, 31.0)) }
                            },
                            onChangeOtDays = { valNum ->
                                val days = valNum.coerceIn(0.0, 31.0)
                                val hrs = ((days * hoursPerDay) * 100.0).roundToLong() / 100.0
                                updateDraft(row.employee) { it.copy(otDays = days, otHours = hrs) }
                            },
                            onChangeOtHours = { valNum ->
                                val hrs = valNum.coerceIn(0.0, 500.0)
                                val days = ((hrs / hoursPerDay) * 1000.0).roundToLong() / 1000.0
                                updateDraft(row.employee) { it.copy(otHours = hrs, otDays = days) }
                            },
                            onChangePieceUnits = { valNum ->
                                updateDraft(row.employee) { it.copy(pieceUnits = valNum.coerceIn(0.0, 1_000_000.0)) }
                            },
                            onChangePieceRate = { valNum ->
                                updateDraft(row.employee) { it.copy(pieceRate = valNum.coerceIn(0.0, 100_000.0)) }
                            },
                            onChangeAdvance = { valNum ->
                                updateDraft(row.employee) {
                                    if (isCompliance) it.copy(complianceAdvance = valNum.coerceAtLeast(0.0))
                                    else it.copy(actualAdvance = valNum.coerceAtLeast(0.0))
                                }
                            },
                            onChangeCarryForward = { valNum ->
                                updateDraft(row.employee) { it.copy(advanceCarryForward = valNum.coerceIn(0.0, 10_000_000.0)) }
                            },
                            onChangeOther = { valNum ->
                                updateDraft(row.employee) {
                                    if (isCompliance) it.copy(complianceOtherDeduction = valNum.coerceAtLeast(0.0))
                                    else it.copy(actualOtherDeduction = valNum.coerceAtLeast(0.0))
                                }
                            }
                        )
                    }
                }
            }
        }

        // Sticky Totals & Save/Generate Bar
        if (targetEmployees.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${sheetType.shortLabel} Total (${totals.employeeCount} crew)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Gross ${PayrollFormatters.formatInr(totals.totalGross)}  •  Ded ${PayrollFormatters.formatInr(totals.totalDeductions)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = PayrollFormatters.formatInr(totals.totalNetPay),
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = if (isCompliance) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSaveAttendance(targetEmployees.map { entryFor(it) }) },
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(0.42f)
                                .testTag("save_attendance_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save")
                        }
                        Button(
                            onClick = {
                                onGenerateSlips(
                                    selectedMonth,
                                    computedRows,
                                    targetEmployees.map { entryFor(it) }
                                )
                            },
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isCompliance) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .weight(0.58f)
                                .testTag("generate_batch_slips_button")
                        ) {
                            Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Make ${sheetType.shortLabel} Slips", maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    if (showAddSiteDialog) {
        AlertDialog(
            onDismissRequest = { showAddSiteDialog = false },
            title = { Text("Add Company / Site") },
            text = {
                OutlinedTextField(
                    value = newSiteName,
                    onValueChange = { newSiteName = it },
                    label = { Text("Site / Client Name") },
                    placeholder = { Text("e.g. Everest, Birlanu, Plant 2") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleaned = DefaultSites.canonicalSiteName(newSiteName)
                        if (cleaned.isNotEmpty()) {
                            onAddSite(activeFirm, cleaned)
                            onSelectSite(cleaned)
                        }
                        newSiteName = ""
                        showAddSiteDialog = false
                    }
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddSiteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showFillAllDialog) {
        AlertDialog(
            onDismissRequest = { showFillAllDialog = false },
            title = { Text("Fill Attendance for Visible Crew") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Quickly set Working & Present days for all ${targetEmployees.size} employees shown, then tweak absentees.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = fillWorkingText,
                        onValueChange = { fillWorkingText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Working Days") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = fillPresentText,
                        onValueChange = { fillPresentText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Present Days") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val w = fillWorkingText.toDoubleOrNull()?.coerceIn(0.0, 31.0) ?: 26.0
                        val p = fillPresentText.toDoubleOrNull()?.coerceIn(0.0, 31.0) ?: 26.0
                        targetEmployees.forEach { emp ->
                            updateDraft(emp) { it.copy(totalWorkingDays = w, presentDays = p) }
                        }
                        showFillAllDialog = false
                    }
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showFillAllDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AttendanceSalaryCard(
    row: SalarySheetRow,
    isCompliance: Boolean,
    hoursPerDay: Double,
    prevCarryForward: Double,
    onChangePresent: (Double) -> Unit,
    onChangeOtDays: (Double) -> Unit,
    onChangeOtHours: (Double) -> Unit,
    onChangePieceUnits: (Double) -> Unit,
    onChangePieceRate: (Double) -> Unit,
    onChangeAdvance: (Double) -> Unit,
    onChangeCarryForward: (Double) -> Unit,
    onChangeOther: (Double) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val showPieceRowInline = row.employee.department.contains("Molding", ignoreCase = true) || row.pieceUnits > 0.0

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = row.employee.fullName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (row.employee.siteLocation.isNotBlank()) {
                            StatusPill(
                                text = row.employee.siteLocation,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Text(
                        text = buildList {
                            if (row.employee.department.isNotBlank()) add(row.employee.department)
                            add("Rate: ${PayrollFormatters.formatInr(row.dailyRate)}/d")
                            if (row.pieceRate > 0.0) add("₹${PayrollFormatters.formatNumber(row.pieceRate)}/unit")
                        }.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = PayrollFormatters.formatInr(row.netPay),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold,
                        color = if (isCompliance) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Net Payable",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (prevCarryForward > 0.0) {
                StatusPill(
                    text = "Carried from last mo.: ${PayrollFormatters.formatInr(prevCarryForward)}",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            // Compact inline inputs for Present Days, OT Days, OT Hours
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactNumField(
                    label = "P. Days",
                    value = row.presentDays,
                    onValueChange = onChangePresent,
                    modifier = Modifier.weight(1f)
                )
                CompactNumField(
                    label = "OT Days",
                    value = row.otDays,
                    onValueChange = onChangeOtDays,
                    maxDecimals = 3,
                    modifier = Modifier.weight(1f)
                )
                CompactNumField(
                    label = "OT Hrs",
                    value = row.otHours,
                    onValueChange = onChangeOtHours,
                    maxDecimals = 2,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = "Auto-sync: enter either OT Days or OT Hrs (1 day = ${PayrollFormatters.formatNumber(hoursPerDay)} hrs)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Inline piece-rate row for Molding crew (or anyone with piece units entered)
            if (showPieceRowInline) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactNumField(
                        label = "Units (Pc.)",
                        value = row.pieceUnits,
                        onValueChange = onChangePieceUnits,
                        modifier = Modifier.weight(1f)
                    )
                    CompactNumField(
                        label = "₹ / Unit",
                        value = row.pieceRate,
                        onValueChange = onChangePieceRate,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "= ${PayrollFormatters.formatInr(row.piecePay)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Live breakdown summary strip — strictly separated between Actual & Compliance
            if (isCompliance) {
                val b = row.complianceBreakupEarned
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = buildList {
                            add("B ${b.basic.toInt()}")
                            if (b.da > 0.0) add("DA ${b.da.toInt()}")
                            if (b.hra > 0.0) add("HRA ${b.hra.toInt()}")
                            if (b.teaCanteen > 0.0) add("Tea ${b.teaCanteen.toInt()}")
                            if (b.conveyance > 0.0) add("Conv ${b.conveyance.toInt()}")
                            if (b.washing > 0.0) add("Wash ${b.washing.toInt()}")
                            if (b.leaveWithWages > 0.0) add("LWW ${b.leaveWithWages.toInt()}")
                            if (row.otPay > 0.0) add("OT ${row.otPay.toInt()}")
                        }.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Gross: ${PayrollFormatters.formatInr(row.grossPay)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = buildList {
                                add("PF ${row.pfDeduction.toInt()}")
                                add("ESI ${row.esicDeduction.toInt()}")
                                add("PT ${row.ptrcDeduction.toInt()}")
                                if (row.mlwfDeduction > 0.0) add("LW ${row.mlwfDeduction.toInt()}")
                                if (row.advanceDeduction > 0.0) add("Adv ${row.advanceDeduction.toInt()}")
                                if (row.otherDeduction > 0.0) add("Oth ${row.otherDeduction.toInt()}")
                            }.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            } else {
                val mandayWage = (row.presentDays * row.dailyRate)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = buildList {
                            add("${PayrollFormatters.formatNumber(row.presentDays)}d × ₹${PayrollFormatters.formatNumber(row.dailyRate)} = ${PayrollFormatters.formatInr(mandayWage)}")
                            if (row.otHours > 0.0 || row.otDays > 0.0) {
                                add("OT ${PayrollFormatters.formatNumber(row.otHours)}h × ₹${PayrollFormatters.formatNumber(row.effectiveOtHourlyRate)} = ${PayrollFormatters.formatInr(row.otPay)}")
                            }
                            if (row.piecePay > 0.0) add("Piece ${PayrollFormatters.formatInr(row.piecePay)}")
                        }.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Gross: ${PayrollFormatters.formatInr(row.grossPay)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = buildList {
                                add("PF ${row.pfDeduction.toInt()}")
                                add("ESI ${row.esicDeduction.toInt()}")
                                add("PT ${row.ptrcDeduction.toInt()}")
                                if (row.mlwfDeduction > 0.0) add("LW ${row.mlwfDeduction.toInt()}")
                                if (row.advanceDeduction > 0.0) add("Adv ${row.advanceDeduction.toInt()}")
                                if (row.otherDeduction > 0.0) add("Oth ${row.otherDeduction.toInt()}")
                            }.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactNumField(
                        label = "Advance (₹)",
                        value = row.advanceDeduction,
                        onValueChange = onChangeAdvance,
                        modifier = Modifier.weight(1f)
                    )
                    CompactNumField(
                        label = "Next Mo. Adv",
                        value = row.advanceCarryForward,
                        onValueChange = onChangeCarryForward,
                        modifier = Modifier.weight(1f)
                    )
                    CompactNumField(
                        label = "Other Ded",
                        value = row.otherDeduction,
                        onValueChange = onChangeOther,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!showPieceRowInline) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactNumField(
                            label = "Piece Units",
                            value = row.pieceUnits,
                            onValueChange = onChangePieceUnits,
                            modifier = Modifier.weight(1f)
                        )
                        CompactNumField(
                            label = "₹ / Unit",
                            value = row.pieceRate,
                            onValueChange = onChangePieceRate,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactNumField(
    label: String,
    value: Double,
    onValueChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
    maxDecimals: Int = 2
) {
    var text by remember {
        mutableStateOf(if (value == 0.0) "" else PayrollFormatters.formatNumber(value, maxDecimals))
    }
    LaunchedEffect(value, maxDecimals) {
        val parsed = text.toDoubleOrNull() ?: 0.0
        if (abs(parsed - value) > 0.0001) {
            text = if (value == 0.0) "" else PayrollFormatters.formatNumber(value, maxDecimals)
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            val filtered = raw.filter { it.isDigit() || it == '.' }
            if (filtered.count { it == '.' } <= 1) {
                text = filtered
                onValueChange(filtered.toDoubleOrNull() ?: 0.0)
            }
        },
        label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
        placeholder = { Text("0") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    )
}
