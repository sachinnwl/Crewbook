package com.example.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.auth.signOutUser
import com.example.data.firestore.CrewBookRepository
import com.example.data.AppThemeMode
import com.example.data.UserPreferences
import com.example.data.model.Candidate
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.PayrollFormatters
import com.example.data.model.PpeStatus
import com.example.data.model.RequisitionStatus
import com.example.data.model.SalarySheetType
import com.example.data.model.UiState
import com.example.ui.components.BillingHubTab
import com.example.ui.components.ComplianceHubTab
import com.example.ui.components.GlobalSyncStatusBanner
import com.example.ui.components.HubTabItem
import com.example.ui.components.HubTabStrip
import com.example.ui.components.ImportHubTab
import com.example.ui.components.PayrollHubTab
import com.example.ui.components.QuickJumpPaletteDialog
import com.example.ui.components.SiteOpsHubTab
import com.example.ui.components.SkillsRatesHubTab
import com.example.ui.components.rememberCrewBookHaptics
import com.example.ui.screens.AdvancesScreen
import com.example.ui.screens.AttendanceUploadScreen
import com.example.ui.screens.BankPayoutScreen
import com.example.ui.screens.ChallanSummaryScreen
import com.example.ui.screens.DashboardScreen
import com.example.util.rememberIsOnline
import com.example.ui.screens.DeductionConfigScreen
import com.example.ui.screens.EcrImportScreen
import com.example.ui.screens.EmployeeDetailScreen
import com.example.ui.screens.EmployeeFormScreen
import com.example.ui.screens.EmployeesScreen
import com.example.ui.screens.HiringBoardScreen
import com.example.ui.screens.PpeLogScreen
import com.example.ui.screens.RateSheetScreen
import com.example.ui.screens.SalarySheetsScreen
import com.example.ui.screens.SalarySlipGeneratorScreen
import com.example.ui.screens.SalarySlipsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SiteCommandCenterScreen
import com.example.ui.screens.SiteProfitScreen
import com.example.ui.screens.SkillLevelsScreen
import com.example.data.firestore.LifecycleRepository
import com.example.data.firestore.PcAccessRepository
import com.example.data.model.ComplianceRecordStatus
import com.example.data.model.EmploymentStatus
import com.example.data.model.IncidentStatus
import com.example.data.model.PcAccessSecurity
import com.example.data.model.PcSession
import com.example.data.model.PcSessionStatus
import com.example.data.model.RaBillStatus
import com.example.data.model.SettlementStatus
import com.example.ui.screens.AllInOneImportScreen
import com.example.ui.screens.BonusGratuityScreen
import com.example.ui.screens.ClraRegistersScreen
import com.example.ui.screens.ComplianceVaultScreen
import com.example.ui.screens.HrLettersScreen
import com.example.ui.screens.LifecycleHubScreen
import com.example.util.HrLetterType
import com.example.ui.screens.PcAccessRequestDialog
import com.example.ui.screens.PcAccessScreen
import com.example.ui.screens.RaBillsScreen
import com.example.ui.screens.SiteIncidentsScreen
import com.example.ui.components.AffectedWorkersDialog
import com.example.ui.screens.AiCopilotSheet
import com.example.ui.viewmodel.AiBusinessContext
import com.example.ui.viewmodel.AiCopilotViewModel
import com.example.ui.viewmodel.CrewBookEvent
import com.example.ui.viewmodel.CrewBookViewModel
import com.example.ui.viewmodel.EmployeeFilter
import com.example.data.firestore.GstBillingRepository
import com.example.ui.screens.GstBillingScreen
import com.example.ui.viewmodel.GstBillingEvent
import com.example.ui.viewmodel.GstBillingViewModel
import com.example.ui.viewmodel.LifecycleUiEvent
import com.example.ui.viewmodel.LifecycleViewModel
import com.example.ui.viewmodel.PdfAction
import com.example.util.PayrollAnomaly
import com.example.util.LifecycleAndStatutoryEngine
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.AppVersionBadgeButton
import com.example.ui.components.VersionChangelogDialog
import com.example.util.AnomalyActionType
import com.example.util.AppUpdaterController
import com.example.util.AttendanceUploadMode
import com.example.util.BankTransferEngine
import com.example.util.LocalBackupManager
import com.example.util.LocalizedText
import com.example.util.PayrollIntelligenceEngine
import com.example.util.PayrollStepKey
import com.example.util.SalarySheetPdfGenerator
import com.example.util.SalarySlipPdfGenerator
import com.example.util.XlsxEngine
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

internal object Routes {
    const val DASHBOARD = "dashboard"
    const val EMPLOYEES = "employees"
    const val SHEETS = "sheets"
    const val SLIPS = "slips"
    const val SETTINGS = "settings"
    const val EMPLOYEE_DETAIL = "employee_detail/{employeeId}"
    const val EMPLOYEE_ADD = "employee_add"
    const val EMPLOYEE_EDIT = "employee_edit/{employeeId}"
    const val ECR_IMPORT = "ecr_import"
    const val RATE_SHEETS = "rate_sheets?firmId={firmId}&site={site}&sheetType={sheetType}"
    const val DEDUCTIONS = "deductions?firmId={firmId}&sheetType={sheetType}"
    const val SLIP_GENERATOR = "slip_generator?employeeId={employeeId}"
    const val ADVANCES = "advances?employeeId={employeeId}"
    const val CHALLAN = "challan"
    const val SITE_PROFIT = "site_profit"
    const val SITE_COMMAND = "site_command?firmId={firmId}&site={site}"
    const val PPE_LOG = "ppe_log?employeeId={employeeId}"
    const val HIRING_BOARD = "hiring_board"
    const val BANK_PAYOUT = "bank_payout?firmId={firmId}&site={site}&monthYear={monthYear}"
    const val ATTENDANCE_UPLOAD = "attendance_upload?firmId={firmId}&site={site}&monthYear={monthYear}&mode={mode}"
    const val LIFECYCLE = "lifecycle?tab={tab}"
    const val RA_BILLS = "ra_bills"
    const val CLRA_REGISTERS = "clra_registers"
    const val COMPLIANCE_VAULT = "compliance_vault"
    const val SITE_INCIDENTS = "site_incidents"
    const val HR_LETTERS = "hr_letters?employeeId={employeeId}&type={type}"
    const val BONUS_GRATUITY = "bonus_gratuity"
    const val PC_ACCESS = "pc_access"
    const val ALL_IN_ONE_IMPORT = "all_in_one_import"
    const val SKILL_LEVELS = "skill_levels"
    const val GST_BILLING = "gst_billing"

    fun lifecycle(tab: Int = 0) = "lifecycle?tab=$tab"
    fun hrLetters(employeeId: String = "", type: HrLetterType = HrLetterType.OFFER_LETTER) =
        "hr_letters?employeeId=${Uri.encode(employeeId)}&type=${type.name}"

    fun siteCommand(firmId: String, site: String) =
        "site_command?firmId=${Uri.encode(firmId)}&site=${Uri.encode(site)}"
    fun employeeDetail(employeeId: String) = "employee_detail/$employeeId"
    fun employeeEdit(employeeId: String) = "employee_edit/$employeeId"
    fun rateSheets(
        firmId: String = DefaultFirms.UTILITY_ID,
        sheetType: SalarySheetType = SalarySheetType.ACTUAL,
        site: String = DefaultSites.ALL_SITES
    ) = "rate_sheets?firmId=${Uri.encode(firmId)}&site=${Uri.encode(site.ifBlank { DefaultSites.ALL_SITES })}&sheetType=${sheetType.name}"
    fun deductions(firmId: String = DefaultFirms.UTILITY_ID, sheetType: SalarySheetType = SalarySheetType.COMPLIANCE) =
        "deductions?firmId=$firmId&sheetType=${sheetType.name}"
    fun slipGenerator(employeeId: String? = null) =
        if (employeeId.isNullOrBlank()) "slip_generator" else "slip_generator?employeeId=$employeeId"
    fun advances(employeeId: String? = null) =
        if (employeeId.isNullOrBlank()) "advances" else "advances?employeeId=$employeeId"
    fun ppeLog(employeeId: String? = null) =
        if (employeeId.isNullOrBlank()) "ppe_log" else "ppe_log?employeeId=$employeeId"
    fun bankPayout(
        firmId: String = DefaultFirms.UTILITY_ID,
        site: String = DefaultSites.ALL_SITES,
        monthYear: String = PayrollFormatters.currentMonthYear()
    ) = "bank_payout?firmId=${Uri.encode(firmId)}&site=${Uri.encode(site.ifBlank { DefaultSites.ALL_SITES })}&monthYear=${Uri.encode(monthYear)}"
    fun attendanceUpload(
        firmId: String = DefaultFirms.UTILITY_ID,
        monthYear: String = PayrollFormatters.currentMonthYear(),
        mode: AttendanceUploadMode = AttendanceUploadMode.MANDAYS,
        site: String = DefaultSites.ALL_SITES
    ) = "attendance_upload?firmId=${Uri.encode(firmId)}&site=${Uri.encode(site.ifBlank { DefaultSites.ALL_SITES })}&monthYear=${Uri.encode(monthYear)}&mode=${mode.name}"
}

private enum class TopTab(
    val route: String,
    val label: String,
    val topTitle: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(Routes.DASHBOARD, "Home", "CrewBook", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    BILLING(Routes.GST_BILLING, "Billing", "Billing Hub", Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong),
    CREW(Routes.EMPLOYEES, "Crew", "Crew Directory", Icons.Rounded.Groups, Icons.Outlined.Groups),
    PAYROLL(Routes.SHEETS, "Payroll", "Payroll Hub", Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    MORE(Routes.SETTINGS, "More", "More & Settings", Icons.Rounded.MoreHoriz, Icons.Outlined.MoreHoriz)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrewBookApp(
    currentUserId: String,
    userEmail: String,
    userDisplayName: String,
    userPrefs: UserPreferences = UserPreferences(),
    onThemeModeChange: (AppThemeMode) -> Unit = {},
    onSheetsTableModeChange: (Boolean) -> Unit = {},
    onSlipsTableModeChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: CrewBookViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CrewBookViewModel(CrewBookRepository(db), currentUserId)
            }
        }
    )
    val lifecycleViewModel: LifecycleViewModel = viewModel(
        key = "lifecycle_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]
                    ?: error("Application missing from CreationExtras")
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                LifecycleViewModel(LifecycleRepository(db), currentUserId)
            }
        }
    )
    val gstViewModel: GstBillingViewModel = viewModel(
        key = "gst_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]
                    ?: error("Application missing from CreationExtras")
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                GstBillingViewModel(currentUserId, GstBillingRepository(db))
            }
        }
    )
    val gstSnapshot by gstViewModel.snapshot.collectAsStateWithLifecycle()
    val tasksAndConfig by gstViewModel.tasksAndConfig.collectAsStateWithLifecycle()
    val ownerTasks = tasksAndConfig.first
    val reminderConfig = tasksAndConfig.second
    val gstSelectedTab by gstViewModel.selectedTab.collectAsStateWithLifecycle()
    val gstPendingDraft by gstViewModel.pendingInvoiceDraft.collectAsStateWithLifecycle()
    val gstIsBusy by gstViewModel.isBusy.collectAsStateWithLifecycle()
    val gstKpis = remember(gstSnapshot) { gstViewModel.computeKpis(gstSnapshot) }
    var showOwnerTasks by remember { mutableStateOf(false) }
    var siteOpsShowPpe by remember { mutableStateOf(false) }
    var siteOpsShowSafety by remember { mutableStateOf(false) }

    // Auto-populate missing Parties & Services from existing invoices (e.g., Everest Industries Ltd for VES)
    LaunchedEffect(gstSnapshot.isLoaded, gstSnapshot.documents.size) {
        if (gstSnapshot.isLoaded && gstSnapshot.documents.isNotEmpty()) {
            gstViewModel.maybeAutoBackfillFromDocs(gstSnapshot)
        }
    }

    // Keep Android system-sound monthly reminders & custom task alarms scheduled
    LaunchedEffect(reminderConfig, ownerTasks) {
        com.example.util.OwnerReminderScheduler.scheduleAll(context, reminderConfig, ownerTasks)
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val currentTab = TopTab.entries.firstOrNull { it.route == currentRoute }

    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = rememberCrewBookHaptics()
    val isOnline = rememberIsOnline()
    var showQuickJump by remember { mutableStateOf(false) }
    var showAiCopilot by remember { mutableStateOf(false) }
    var billingHubTab by remember { mutableStateOf(BillingHubTab.DOCUMENTS) }
    var payrollHubTab by remember { mutableStateOf(PayrollHubTab.SHEETS) }
    var complianceHubTab by remember { mutableStateOf(ComplianceHubTab.CHALLAN) }
    var siteOpsHubTab by remember { mutableStateOf(SiteOpsHubTab.OVERVIEW) }
    var skillsRatesHubTab by remember { mutableStateOf(SkillsRatesHubTab.SKILLS) }
    var importHubTab by remember { mutableStateOf(ImportHubTab.ALL_IN_ONE) }
    val aiCopilotViewModel: AiCopilotViewModel = viewModel(key = "ai_$currentUserId")
    val aiBriefingRepo = remember(currentUserId, context) {
        val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
        CrewBookRepository(db)
    }
    val localGstBackupRepo = remember(currentUserId, context) {
        val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
        GstBillingRepository(db)
    }
    var localBackupBusy by remember { mutableStateOf(false) }
    var localBackupIncludePhotos by remember { mutableStateOf(false) }
    val aiBriefingState by aiCopilotViewModel.briefingState.collectAsStateWithLifecycle()
    val aiScanState by aiCopilotViewModel.scanState.collectAsStateWithLifecycle()
    val aiDraftState by aiCopilotViewModel.draftState.collectAsStateWithLifecycle()
    val aiChatMessages by aiCopilotViewModel.chatMessages.collectAsStateWithLifecycle()
    val aiChatStatus by aiCopilotViewModel.chatStatus.collectAsStateWithLifecycle()
    LaunchedEffect(currentUserId) {
        aiBriefingRepo.observeAiBriefing(currentUserId).collect { savedJson ->
            aiCopilotViewModel.hydrateSavedBriefing(savedJson)
        }
    }

    val firms by viewModel.firmsState.collectAsStateWithLifecycle()
    val skillLevels by viewModel.skillLevelsState.collectAsStateWithLifecycle()
    val empCompBreakups by viewModel.empCompBreakupsState.collectAsStateWithLifecycle()
    val deductionConfigs by viewModel.deductionConfigsState.collectAsStateWithLifecycle()
    val attendanceRecords by viewModel.attendanceState.collectAsStateWithLifecycle()
    val monthlyBillings by viewModel.monthlyBillingState.collectAsStateWithLifecycle()
    val advances by viewModel.advancesState.collectAsStateWithLifecycle()
    val siteExpenses by viewModel.siteExpensesState.collectAsStateWithLifecycle()
    val employeeDocs by viewModel.employeeDocsState.collectAsStateWithLifecycle()
    val ppeIssues by viewModel.ppeIssuesState.collectAsStateWithLifecycle()
    val jobRequisitions by viewModel.jobRequisitionsState.collectAsStateWithLifecycle()
    val candidates by viewModel.candidatesState.collectAsStateWithLifecycle()
    val transfers by lifecycleViewModel.transfers.collectAsStateWithLifecycle()
    val exitSettlements by lifecycleViewModel.exitSettlements.collectAsStateWithLifecycle()
    val raBills by lifecycleViewModel.raBills.collectAsStateWithLifecycle()
    val complianceRecords by lifecycleViewModel.complianceRecords.collectAsStateWithLifecycle()
    val siteIncidents by lifecycleViewModel.siteIncidents.collectAsStateWithLifecycle()
    val selectedFirmId by viewModel.selectedFirmId.collectAsStateWithLifecycle()
    val selectedSite by viewModel.selectedSite.collectAsStateWithLifecycle()
    val employeesState by viewModel.employeesState.collectAsStateWithLifecycle()
    val slipsState by viewModel.salarySlipsState.collectAsStateWithLifecycle()
    val dashboardSummary by viewModel.dashboardSummary.collectAsStateWithLifecycle()
    val employeeSearch by viewModel.employeeSearch.collectAsStateWithLifecycle()
    val employeeFilter by viewModel.employeeFilter.collectAsStateWithLifecycle()
    val slipMonthFilter by viewModel.slipMonthFilter.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    var pendingHireCandidate by remember { mutableStateOf<Candidate?>(null) }

    LaunchedEffect(gstViewModel) {
        gstViewModel.events.collect { ev ->
            when (ev) {
                is GstBillingEvent.ShowMessage -> snackbarHostState.showSnackbar(ev.text)
                is GstBillingEvent.ShowError -> snackbarHostState.showSnackbar(ev.text)
                is GstBillingEvent.ShowUndo -> {
                    val result = snackbarHostState.showSnackbar(
                        message = ev.text,
                        actionLabel = "UNDO",
                        duration = SnackbarDuration.Long
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        haptics.confirm()
                        ev.onUndo()
                    }
                }
                is GstBillingEvent.ShareText -> {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, ev.title)
                        putExtra(Intent.EXTRA_TEXT, ev.text)
                    }
                    context.startActivity(Intent.createChooser(send, ev.title))
                }
                is GstBillingEvent.ShareFile -> {
                    runCatching {
                        com.example.util.GstShareHelper.shareFileChooser(
                            context, ev.file, ev.mimeType, ev.title, ev.bodyText
                        )
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(err.message ?: "Unable to share file.")
                    }
                }
                is GstBillingEvent.ShareWhatsApp -> {
                    runCatching {
                        com.example.util.GstShareHelper.sharePdfOnWhatsApp(
                            context, ev.file, ev.message, ev.phone
                        )
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(err.message ?: "Unable to open WhatsApp.")
                    }
                }
                is GstBillingEvent.ShareEmail -> {
                    runCatching {
                        com.example.util.GstShareHelper.sharePdfByEmail(
                            context, ev.file, ev.toEmail, ev.subject, ev.body
                        )
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(err.message ?: "Unable to open email app.")
                    }
                }
                is GstBillingEvent.PrintPdf -> {
                    runCatching {
                        com.example.util.GstShareHelper.printPdf(context, ev.file, ev.jobName)
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(err.message ?: "Unable to open print preview.")
                    }
                }
                is GstBillingEvent.CopyText -> {
                    com.example.util.GstShareHelper.copySummaryToClipboard(context, ev.label, ev.text)
                    snackbarHostState.showSnackbar("Copied ${ev.label} summary to clipboard.")
                }
            }
        }
    }

    val pcAccessRepo = remember(context) { PcAccessRepository(context) }
    val pcConfig by remember(pcAccessRepo, currentUserId) {
        pcAccessRepo.observeConfig(currentUserId)
    }.collectAsStateWithLifecycle(initialValue = null)
    val pcSessions by remember(pcAccessRepo, currentUserId) {
        pcAccessRepo.observeSessions(currentUserId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    var activePairingCode by remember { mutableStateOf("") }
    var activePairingExpiresAtMs by remember { mutableStateOf(0L) }
    var dismissedPcRequestIds by remember { mutableStateOf(setOf<String>()) }
    val pendingPcSessions = remember(pcSessions) {
        pcSessions.filter { it.statusEnum == PcSessionStatus.PENDING }
    }
    val nextPopupSession: PcSession? = remember(pendingPcSessions, dismissedPcRequestIds) {
        pendingPcSessions.firstOrNull { it.id !in dismissedPcRequestIds }
    }

    val employeesList = (employeesState as? UiState.Success)?.data.orEmpty()
    val slipsList = (slipsState as? UiState.Success)?.data.orEmpty()
    val currentMonthKey = PayrollFormatters.currentMonthYear()

    val closeSteps = remember(
        selectedFirmId, selectedSite, currentMonthKey,
        employeesList, attendanceRecords, slipsList, deductionConfigs, advances
    ) {
        PayrollIntelligenceEngine.computeCloseSteps(
            firmId = selectedFirmId,
            siteLocation = selectedSite,
            monthYear = currentMonthKey,
            sheetType = SalarySheetType.ACTUAL,
            employees = employeesList,
            attendanceRecords = attendanceRecords,
            slips = slipsList,
            deductionConfigs = deductionConfigs,
            advances = advances
        )
    }
    val skillDriftItems = remember(employeesList, skillLevels, selectedFirmId, selectedSite) {
        PayrollIntelligenceEngine.detectSkillRateDrifts(
            employees = employeesList,
            skillLevels = skillLevels,
            firmId = selectedFirmId,
            siteLocation = selectedSite
        )
    }
    val anomalies = remember(
        selectedFirmId, selectedSite, currentMonthKey,
        employeesList, skillLevels, attendanceRecords, slipsList, advances,
        monthlyBillings, ppeIssues, jobRequisitions,
        exitSettlements, raBills, complianceRecords, siteIncidents
    ) {
        val core = PayrollIntelligenceEngine.detectAnomalies(
            firmId = selectedFirmId,
            siteLocation = selectedSite,
            monthYear = currentMonthKey,
            sheetType = SalarySheetType.ACTUAL,
            employees = employeesList,
            attendanceRecords = attendanceRecords,
            slips = slipsList,
            advances = advances,
            monthlyBillings = monthlyBillings,
            ppeIssues = ppeIssues,
            jobRequisitions = jobRequisitions
        )
        val skillAlerts = PayrollIntelligenceEngine.buildSkillAlerts(
            employees = employeesList,
            skillLevels = skillLevels,
            firmId = selectedFirmId,
            siteLocation = selectedSite,
            monthYear = currentMonthKey
        )
        val ops = PayrollIntelligenceEngine.buildOperationalAlerts(
            firmId = selectedFirmId,
            monthYear = currentMonthKey,
            employees = employeesList,
            settlements = exitSettlements,
            raBills = raBills,
            complianceRecords = complianceRecords,
            incidents = siteIncidents
        )
        (ops + skillAlerts + core).sortedBy { it.severity.rank }
    }
    val siteHubRows = remember(
        firms, selectedFirmId, currentMonthKey,
        employeesList, attendanceRecords, slipsList, deductionConfigs,
        advances, monthlyBillings, ppeIssues, jobRequisitions
    ) {
        PayrollIntelligenceEngine.buildSiteHubRows(
            firms = firms,
            selectedFirmId = selectedFirmId,
            monthYear = currentMonthKey,
            employees = employeesList,
            attendanceRecords = attendanceRecords,
            slips = slipsList,
            deductionConfigs = deductionConfigs,
            advances = advances,
            monthlyBillings = monthlyBillings,
            ppeIssues = ppeIssues,
            jobRequisitions = jobRequisitions
        )
    }

    val defaultFirmIdForCreate = if (selectedFirmId == DefaultFirms.ALL_FIRMS_ID) {
        DefaultFirms.UTILITY_ID
    } else selectedFirmId
    val defaultFirmPrefix = firms.firstOrNull { it.id == defaultFirmIdForCreate }?.shortCode ?: "UES"

    val appContext = context.applicationContext
    val updater = remember(appContext, scope) { AppUpdaterController(appContext, scope) }
    val updateConfig by updater.config.collectAsStateWithLifecycle()
    val updateState by updater.state.collectAsStateWithLifecycle()
    val showUpdateDialog by updater.showDialog.collectAsStateWithLifecycle()
    var showChangelogDialog by remember { mutableStateOf(false) }
    var inspectedAnomaly by remember { mutableStateOf<PayrollAnomaly?>(null) }

    fun dispatchAnomaly(alert: PayrollAnomaly) {
        when (alert.actionType) {
            AnomalyActionType.OPEN_RATE_SHEETS -> {
                skillsRatesHubTab = SkillsRatesHubTab.RATE_SHEET
                navController.navigate(Routes.rateSheets(alert.firmId, SalarySheetType.ACTUAL, alert.siteLocation))
            }
            AnomalyActionType.OPEN_MANDAYS_UPLOAD -> navController.navigate(Routes.attendanceUpload(alert.firmId, alert.monthYear, AttendanceUploadMode.MANDAYS, alert.siteLocation))
            AnomalyActionType.OPEN_OT_UPLOAD -> navController.navigate(Routes.attendanceUpload(alert.firmId, alert.monthYear, AttendanceUploadMode.OT_DAYS, alert.siteLocation))
            AnomalyActionType.OPEN_SALARY_SHEETS -> {
                payrollHubTab = PayrollHubTab.SHEETS
                navController.navigate(Routes.SHEETS) {
                    popUpTo(Routes.DASHBOARD) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            AnomalyActionType.OPEN_SLIPS -> {
                payrollHubTab = PayrollHubTab.SLIPS
                navController.navigate(Routes.SHEETS) {
                    popUpTo(Routes.DASHBOARD) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            AnomalyActionType.OPEN_BANK_PAYOUT -> navController.navigate(Routes.bankPayout(alert.firmId, alert.siteLocation, alert.monthYear))
            AnomalyActionType.OPEN_EMPLOYEES -> navController.navigate(Routes.EMPLOYEES) {
                popUpTo(Routes.DASHBOARD) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
            AnomalyActionType.OPEN_ADVANCES -> {
                payrollHubTab = PayrollHubTab.ADVANCES
                navController.navigate(Routes.SHEETS) {
                    popUpTo(Routes.DASHBOARD) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            AnomalyActionType.OPEN_SITE_PROFIT -> {
                billingHubTab = BillingHubTab.SITE_PROFIT
                navController.navigate(Routes.GST_BILLING) {
                    popUpTo(Routes.DASHBOARD) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            AnomalyActionType.OPEN_PPE_LOG -> {
                siteOpsHubTab = SiteOpsHubTab.PPE
                navController.navigate(Routes.ppeLog())
            }
            AnomalyActionType.OPEN_HIRING_BOARD -> navController.navigate(Routes.HIRING_BOARD)
            AnomalyActionType.OPEN_SITE_COMMAND -> {
                siteOpsHubTab = SiteOpsHubTab.OVERVIEW
                navController.navigate(Routes.siteCommand(alert.firmId, alert.siteLocation))
            }
            AnomalyActionType.OPEN_LIFECYCLE -> navController.navigate(Routes.lifecycle(2))
            AnomalyActionType.OPEN_RA_BILLS -> {
                billingHubTab = BillingHubTab.RA_BILLS
                navController.navigate(Routes.GST_BILLING) {
                    popUpTo(Routes.DASHBOARD) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            AnomalyActionType.OPEN_COMPLIANCE -> {
                complianceHubTab = ComplianceHubTab.VAULT
                navController.navigate(Routes.COMPLIANCE_VAULT)
            }
            AnomalyActionType.OPEN_INCIDENTS -> {
                siteOpsHubTab = SiteOpsHubTab.SAFETY
                navController.navigate(Routes.SITE_INCIDENTS)
            }
            AnomalyActionType.SYNC_SKILL_RATES -> viewModel.syncSkillRateDrifts(skillDriftItems)
        }
    }

    LaunchedEffect(updater) {
        updater.autoCheckIfEnabled()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, updater) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                updater.refreshInstallPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(lifecycleViewModel) {
        lifecycleViewModel.events.collect { event ->
            when (event) {
                is LifecycleUiEvent.Message -> snackbarHostState.showSnackbar(event.text)
                is LifecycleUiEvent.Error -> snackbarHostState.showSnackbar(event.text)
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CrewBookEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is CrewBookEvent.ShowError -> snackbarHostState.showSnackbar(event.message)
                is CrewBookEvent.PdfReady -> {
                    val localizedCaption = LocalizedText.whatsappSlipMessage(event.slip)
                    when (event.action) {
                        PdfAction.PREVIEW -> SalarySlipPdfGenerator.previewPdfFile(context, event.file)
                        PdfAction.SHARE -> SalarySlipPdfGenerator.sharePdfFile(
                            context = context,
                            pdfFile = event.file,
                            employeeName = event.slip.employeeName,
                            periodLabel = event.slip.periodLabel,
                            employeeMobile = event.slip.employeeMobile,
                            preferWhatsApp = false,
                            messageText = localizedCaption
                        )
                        PdfAction.WHATSAPP -> SalarySlipPdfGenerator.sharePdfFile(
                            context = context,
                            pdfFile = event.file,
                            employeeName = event.slip.employeeName,
                            periodLabel = event.slip.periodLabel,
                            employeeMobile = event.slip.employeeMobile,
                            preferWhatsApp = true,
                            messageText = localizedCaption
                        )
                    }
                }
                is CrewBookEvent.SheetPdfReady -> {
                    if (event.preview) {
                        SalarySheetPdfGenerator.previewSheetPdf(context, event.file)
                    } else {
                        SalarySheetPdfGenerator.shareSheetPdf(context, event.file, event.subject, event.body)
                    }
                }
                is CrewBookEvent.XlsxReady -> {
                    XlsxEngine.shareXlsxFile(context, event.file, event.subject, event.body)
                }
                is CrewBookEvent.FileReady -> {
                    BankTransferEngine.shareExportedFile(context, event.file, event.mimeType, event.subject)
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (currentTab != null) {
                    Column {
                        TopAppBar(
                            title = {
                                Text(
                                    text = currentTab.topTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            actions = {
                                IconButton(
                                    onClick = {
                                        haptics.tap()
                                        showAiCopilot = true
                                    },
                                    modifier = Modifier.testTag("topbar_ai_copilot_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = "CrewBook AI Copilot",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        haptics.tap()
                                        showQuickJump = true
                                    },
                                    modifier = Modifier.testTag("topbar_quick_jump_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = "Quick jump search"
                                    )
                                }
                                val hasUpdate = updateState is com.example.util.UpdateState.UpdateAvailable ||
                                    updateState is com.example.util.UpdateState.ReadyToInstall ||
                                    updateState is com.example.util.UpdateState.Downloading
                                AppVersionBadgeButton(
                                    hasUpdate = hasUpdate,
                                    onClick = {
                                        haptics.tap()
                                        showChangelogDialog = true
                                    }
                                )
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            )
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                    }
                }
            },
            bottomBar = {
                if (!useRail && currentTab != null) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            TopTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        haptics.tap()
                                        navController.navigate(tab.route) {
                                            popUpTo(Routes.DASHBOARD) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            },
            floatingActionButton = {
                when (currentTab) {
                    TopTab.CREW -> {
                        ExtendedFloatingActionButton(
                            onClick = {
                                haptics.tap()
                                pendingHireCandidate = null
                                navController.navigate(Routes.EMPLOYEE_ADD)
                            },
                            icon = { Icon(Icons.Rounded.PersonAdd, contentDescription = null) },
                            text = { Text("Add Crew") },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_employee")
                        )
                    }
                    TopTab.PAYROLL -> {
                        if (payrollHubTab == PayrollHubTab.SLIPS) {
                            ExtendedFloatingActionButton(
                                onClick = {
                                    haptics.tap()
                                    navController.navigate(Routes.slipGenerator())
                                },
                                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                text = { Text("New Slip") },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("fab_new_slip")
                            )
                        }
                    }
                    else -> Unit
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && currentTab != null) {
                    Row(modifier = Modifier.fillMaxHeight()) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                        ) {
                            TopTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(Routes.DASHBOARD) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    GlobalSyncStatusBanner(isOnline = isOnline)
                    NavHost(
                        navController = navController,
                        startDestination = Routes.DASHBOARD,
                        modifier = Modifier.weight(1f),
                    enterTransition = {
                        fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                            slideInVertically(animationSpec = tween(220, easing = FastOutSlowInEasing)) { it / 28 }
                    },
                    exitTransition = {
                        fadeOut(animationSpec = tween(150))
                    },
                    popEnterTransition = {
                        fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing))
                    },
                    popExitTransition = {
                        fadeOut(animationSpec = tween(150))
                    }
                ) {
                    composable(Routes.DASHBOARD) {
                        val activeFirmScope = if (selectedFirmId == DefaultFirms.ALL_FIRMS_ID) "" else selectedFirmId
                        val cockpitKpis = remember(gstSnapshot, activeFirmScope) {
                            gstViewModel.computeKpis(gstSnapshot, activeFirmScope)
                        }
                        val cockpitIsTrader = remember(gstSnapshot, activeFirmScope) {
                            if (activeFirmScope.isNotBlank()) gstSnapshot.settings.forFirm(activeFirmScope).isTrader
                            else gstSnapshot.settings.byFirm.values.any { it.isTrader }
                        }
                        val cockpitOverdue = remember(gstSnapshot, activeFirmScope) {
                            val docs = if (activeFirmScope.isBlank()) gstSnapshot.documents else gstSnapshot.documents.filter { it.firmId == activeFirmScope }
                            com.example.util.GstBridgeAndAging.overdueDocsWithDays(docs, PayrollFormatters.todayIso())
                        }
                        val cockpit = remember(cockpitKpis, cockpitIsTrader, cockpitOverdue) {
                            com.example.ui.screens.OwnerCockpitSummary(
                                isTrader = cockpitIsTrader,
                                billedFy = cockpitKpis.totalBilledFy,
                                collectedFy = cockpitKpis.totalCollectedFy,
                                outstanding = cockpitKpis.outstanding,
                                lowStockCount = cockpitKpis.lowStockCount,
                                overdueInvoices = cockpitOverdue
                            )
                        }
                        val groupPnl = remember(firms, gstSnapshot, slipsList, employeesList) {
                            com.example.util.CrewBookRuleEngine.computeGroupPnlRollup(
                                firms = firms,
                                docs = gstSnapshot.documents,
                                payments = gstSnapshot.payments,
                                slips = slipsList,
                                items = gstSnapshot.items,
                                employees = employeesList,
                                settingsByFirm = gstSnapshot.settings.byFirm,
                                todayIso = PayrollFormatters.todayIso()
                            )
                        }
                        val calFirm = firms.firstOrNull { it.id == activeFirmScope } ?: firms.firstOrNull()
                        val calFirmSettings = calFirm?.let { gstSnapshot.settings.forFirm(it.id, it.gstNumber) }
                        val calDoneKeys = remember(calFirmSettings?.filingChecksJson, currentMonthKey) {
                            runCatching {
                                val raw = calFirmSettings?.filingChecksJson.orEmpty()
                                if (raw.isBlank()) emptySet<String>()
                                else {
                                    val arr = org.json.JSONObject(raw).optJSONArray(currentMonthKey) ?: org.json.JSONArray()
                                    (0 until arr.length()).map { arr.optString(it) }.toSet()
                                }
                            }.getOrDefault(emptySet())
                        }
                        val calendarItems = remember(currentMonthKey, calDoneKeys) {
                            com.example.util.CrewBookRuleEngine.buildMonthlyOwnerCalendar(
                                monthKey = currentMonthKey,
                                completedKeys = calDoneKeys,
                                todayIso = PayrollFormatters.todayIso()
                            )
                        }
                        val cycleWindow = remember(currentMonthKey, reminderConfig) {
                            com.example.util.CrewBookRuleEngine.computeBillingCycleWindow(
                                currentMonthKey,
                                reminderConfig.billingCycleStartDay,
                                reminderConfig.billingCycleEndDay
                            )
                        }
                        val openTasksCount = remember(ownerTasks) { ownerTasks.count { !it.completed } }
                        DashboardScreen(
                            summary = dashboardSummary,
                            firms = firms,
                            allEmployees = employeesList,
                            selectedFirmId = selectedFirmId,
                            userDisplayName = userDisplayName,
                            closeSteps = closeSteps,
                            anomalies = anomalies,
                            siteHubRows = siteHubRows,
                            cockpit = cockpit,
                            groupPnl = groupPnl,
                            calendarItems = calendarItems,
                            cycleLabel = cycleWindow.label,
                            openTasksCount = openTasksCount,
                            onOpenTasks = { showOwnerTasks = true },
                            onToggleCalendarItem = { itemKey ->
                                if (calFirm != null && calFirmSettings != null) {
                                    val nextSet = if (itemKey in calDoneKeys) calDoneKeys - itemKey else calDoneKeys + itemKey
                                    val rootObj = runCatching {
                                        if (calFirmSettings.filingChecksJson.isBlank()) org.json.JSONObject()
                                        else org.json.JSONObject(calFirmSettings.filingChecksJson)
                                    }.getOrDefault(org.json.JSONObject())
                                    val arr = org.json.JSONArray()
                                    nextSet.forEach { arr.put(it) }
                                    rootObj.put(currentMonthKey, arr)
                                    gstViewModel.saveFirmSettings(calFirm.id, calFirmSettings.copy(filingChecksJson = rootObj.toString()))
                                }
                            },
                            onSelectFirm = viewModel::setSelectedFirm,
                            onOpenBilling = {
                                billingHubTab = BillingHubTab.DOCUMENTS
                                navController.navigate(Routes.GST_BILLING) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onNewInvoice = {
                                val targetFirm = firms.firstOrNull { it.id == activeFirmScope } ?: firms.firstOrNull()
                                val fs = gstSnapshot.settings.forFirm(targetFirm?.id.orEmpty(), targetFirm?.gstNumber.orEmpty())
                                val today = PayrollFormatters.todayIso()
                                gstViewModel.queueInvoiceDraft(
                                    com.example.data.model.GstDocument(
                                        docType = com.example.data.model.GstDocType.TAX_INVOICE,
                                        firmId = targetFirm?.id ?: DefaultFirms.UTILITY_ID,
                                        firmName = targetFirm?.companyName.orEmpty(),
                                        firmGstin = targetFirm?.gstNumber.orEmpty(),
                                        firmStateCode = fs.stateCode,
                                        issueDate = today,
                                        dueDate = com.example.util.GstBridgeAndAging.addDaysIso(today, 30),
                                        status = com.example.data.model.GstDocStatus.DRAFT
                                    )
                                )
                                billingHubTab = BillingHubTab.DOCUMENTS
                                navController.navigate(Routes.GST_BILLING) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onSendOverdueReminder = { doc ->
                                gstViewModel.sendOverdueWhatsAppReminder(context, doc, firms.firstOrNull { it.id == doc.firmId })
                            },
                            onAddEmployee = {
                                pendingHireCandidate = null
                                navController.navigate(Routes.EMPLOYEE_ADD)
                            },
                            onGenerateSlip = { navController.navigate(Routes.slipGenerator()) },
                            onImportEcr = { navController.navigate(Routes.ECR_IMPORT) },
                            onOpenSalarySheets = {
                                navController.navigate(Routes.SHEETS) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenRateSheets = {
                                navController.navigate(Routes.rateSheets(defaultFirmIdForCreate, SalarySheetType.ACTUAL, selectedSite))
                            },
                            onOpenAdvances = {
                                payrollHubTab = PayrollHubTab.ADVANCES
                                navController.navigate(Routes.SHEETS) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenChallan = {
                                complianceHubTab = ComplianceHubTab.CHALLAN
                                navController.navigate(Routes.COMPLIANCE_VAULT)
                            },
                            onOpenProfit = {
                                billingHubTab = BillingHubTab.SITE_PROFIT
                                navController.navigate(Routes.GST_BILLING) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenMandaysUpload = {
                                navController.navigate(
                                    Routes.attendanceUpload(
                                        firmId = defaultFirmIdForCreate,
                                        monthYear = PayrollFormatters.currentMonthYear(),
                                        mode = AttendanceUploadMode.MANDAYS,
                                        site = selectedSite
                                    )
                                )
                            },
                            onOpenOtDaysUpload = {
                                navController.navigate(
                                    Routes.attendanceUpload(
                                        firmId = defaultFirmIdForCreate,
                                        monthYear = PayrollFormatters.currentMonthYear(),
                                        mode = AttendanceUploadMode.OT_DAYS,
                                        site = selectedSite
                                    )
                                )
                            },
                            onOpenBankPayout = {
                                navController.navigate(
                                    Routes.bankPayout(
                                        firmId = defaultFirmIdForCreate,
                                        site = selectedSite,
                                        monthYear = PayrollFormatters.currentMonthYear()
                                    )
                                )
                            },
                            onOpenEmployees = { filterKycPending ->
                                viewModel.setEmployeeFilter(
                                    if (filterKycPending) EmployeeFilter.KYC_PENDING else EmployeeFilter.ALL
                                )
                                navController.navigate(Routes.EMPLOYEES) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenEmployee = { empId -> navController.navigate(Routes.employeeDetail(empId)) },
                            onOpenSite = { site ->
                                viewModel.setSelectedSite(
                                    if (site.equals("Unassigned", ignoreCase = true)) DefaultSites.ALL_SITES else site
                                )
                                viewModel.setEmployeeFilter(EmployeeFilter.ACTIVE)
                                navController.navigate(Routes.EMPLOYEES) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenFirmSite = { firmId, site ->
                                viewModel.setSelectedFirm(firmId)
                                viewModel.setSelectedSite(
                                    if (site.equals("Unassigned", ignoreCase = true)) DefaultSites.ALL_SITES else site
                                )
                                viewModel.setEmployeeFilter(EmployeeFilter.ACTIVE)
                                navController.navigate(Routes.EMPLOYEES) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenSiteCommand = { firmId, site ->
                                navController.navigate(Routes.siteCommand(firmId, site))
                            },
                            onStepClick = { step ->
                                when (step.key) {
                                    PayrollStepKey.RATES -> navController.navigate(Routes.rateSheets(step.firmId, SalarySheetType.ACTUAL, step.siteLocation))
                                    PayrollStepKey.MANDAYS -> navController.navigate(Routes.attendanceUpload(step.firmId, step.monthYear, AttendanceUploadMode.MANDAYS, step.siteLocation))
                                    PayrollStepKey.OT -> navController.navigate(Routes.attendanceUpload(step.firmId, step.monthYear, AttendanceUploadMode.OT_DAYS, step.siteLocation))
                                    PayrollStepKey.SHEET -> {
                                        payrollHubTab = PayrollHubTab.SHEETS
                                        navController.navigate(Routes.SHEETS) {
                                            popUpTo(Routes.DASHBOARD) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                    PayrollStepKey.SLIPS -> {
                                        payrollHubTab = PayrollHubTab.SLIPS
                                        navController.navigate(Routes.SHEETS) {
                                            popUpTo(Routes.DASHBOARD) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                    PayrollStepKey.NEFT -> {
                                        payrollHubTab = PayrollHubTab.BANK_PAYOUT
                                        navController.navigate(Routes.SHEETS) {
                                            popUpTo(Routes.DASHBOARD) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                }
                            },
                            onAnomalyClick = { alert ->
                                if (alert.affectedWorkers.isNotEmpty()) {
                                    inspectedAnomaly = alert
                                } else {
                                    dispatchAnomaly(alert)
                                }
                            },
                            onOpenSlips = {
                                payrollHubTab = PayrollHubTab.SLIPS
                                navController.navigate(Routes.SHEETS) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenSettings = {
                                navController.navigate(Routes.SETTINGS) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onShareSlip = { slip -> viewModel.exportSlipPdf(context, slip, PdfAction.SHARE) },
                            onPreviewSlip = { slip -> viewModel.exportSlipPdf(context, slip, PdfAction.PREVIEW) }
                        )
                    }

                    composable(Routes.EMPLOYEES) {
                        EmployeesScreen(
                            employeesState = employeesState,
                            firms = firms,
                            selectedFirmId = selectedFirmId,
                            selectedSite = selectedSite,
                            searchQuery = employeeSearch,
                            activeFilter = employeeFilter,
                            onSelectFirm = viewModel::setSelectedFirm,
                            onSelectSite = viewModel::setSelectedSite,
                            onSearchChange = viewModel::setEmployeeSearch,
                            onFilterChange = viewModel::setEmployeeFilter,
                            onEmployeeClick = { empId -> navController.navigate(Routes.employeeDetail(empId)) },
                            onAddEmployee = {
                                pendingHireCandidate = null
                                navController.navigate(Routes.EMPLOYEE_ADD)
                            },
                            onImportEcr = { navController.navigate(Routes.ECR_IMPORT) },
                            onOpenRateSheets = {
                                navController.navigate(Routes.rateSheets(defaultFirmIdForCreate, SalarySheetType.ACTUAL))
                            },
                            onOpenAllInOneImport = { navController.navigate(Routes.ALL_IN_ONE_IMPORT) },
                            onGenerateSlipForEmployee = { empId -> navController.navigate(Routes.slipGenerator(empId)) },
                            isSaving = isSaving,
                            onMoveEmployeesToSite = viewModel::assignSiteToEmployees,
                            skillLevels = skillLevels,
                            onOpenSkillLevels = { navController.navigate(Routes.SKILL_LEVELS) },
                            onAssignSkillToEmployees = { empIds, skill, applyActual, applyCompliance, onDone ->
                                viewModel.assignSkillLevelToEmployees(empIds, skill, applyActual, applyCompliance, false, onDone)
                            },
                            onAssignSkillWithDesignation = { empIds, skill, applyActual, applyCompliance, updateDesig, onDone ->
                                viewModel.assignSkillLevelToEmployees(empIds, skill, applyActual, applyCompliance, updateDesig, onDone)
                            }
                        )
                    }

                    composable(Routes.SHEETS) {
                        val pendingSlipsCount = remember(slipsList, currentMonthKey) {
                            slipsList.count { it.monthYear == currentMonthKey && it.paymentStatus == "PENDING" }
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            HubTabStrip(
                                tabs = listOf(
                                    HubTabItem(PayrollHubTab.SHEETS.key, PayrollHubTab.SHEETS.label),
                                    HubTabItem(PayrollHubTab.SLIPS.key, PayrollHubTab.SLIPS.label, badgeCount = pendingSlipsCount),
                                    HubTabItem(PayrollHubTab.ADVANCES.key, PayrollHubTab.ADVANCES.label),
                                    HubTabItem(PayrollHubTab.BANK_PAYOUT.key, PayrollHubTab.BANK_PAYOUT.label)
                                ),
                                selectedId = payrollHubTab.key,
                                onSelect = { key ->
                                    haptics.tap()
                                    payrollHubTab = PayrollHubTab.entries.firstOrNull { it.key == key } ?: PayrollHubTab.SHEETS
                                },
                                testTagPrefix = "payroll_hub_tab"
                            )
                            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                when (payrollHubTab) {
                                    PayrollHubTab.SHEETS -> SalarySheetsScreen(
                                        firms = firms,
                                        selectedFirmId = selectedFirmId,
                                        selectedSite = selectedSite,
                                        employees = employeesList,
                                        attendanceRecords = attendanceRecords,
                                        deductionConfigs = deductionConfigs,
                                        monthlyBillings = monthlyBillings,
                                        advances = advances,
                                        slips = slipsList,
                                        empCompBreakups = empCompBreakups,
                                        skillLevels = skillLevels,
                                        isSaving = isSaving,
                                        onSelectFirm = viewModel::setSelectedFirm,
                                        onSelectSite = viewModel::setSelectedSite,
                                        onAddSite = viewModel::addSiteToFirm,
                                        onOpenDeductions = { firmId, sheetType ->
                                            navController.navigate(Routes.deductions(firmId, sheetType))
                                        },
                                        onOpenRateSheets = { firmId, site, sheetType ->
                                            skillsRatesHubTab = SkillsRatesHubTab.RATE_SHEET
                                            navController.navigate(Routes.rateSheets(firmId, sheetType, site))
                                        },
                                        onOpenAttendanceUpload = { firmId, site, monthYear, mode ->
                                            navController.navigate(Routes.attendanceUpload(firmId, monthYear, mode, site))
                                        },
                                        onOpenAdvances = { payrollHubTab = PayrollHubTab.ADVANCES },
                                        onOpenChallan = {
                                            complianceHubTab = ComplianceHubTab.CHALLAN
                                            navController.navigate(Routes.COMPLIANCE_VAULT)
                                        },
                                        onOpenProfit = {
                                            billingHubTab = BillingHubTab.SITE_PROFIT
                                            navController.navigate(Routes.GST_BILLING) {
                                                popUpTo(Routes.DASHBOARD) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        onSaveAttendance = { entries -> viewModel.saveAttendanceEntries(entries) },
                                        onSaveBilling = viewModel::saveMonthlyBilling,
                                        onExportExcel = { firm, siteLabel, monthYear, sheetType, rows, totals, svcPct, billAmt ->
                                            viewModel.exportSalarySheetXlsx(
                                                context, firm, siteLabel, monthYear, sheetType, rows, totals,
                                                serviceChargePercent = svcPct,
                                                clientBillAmount = billAmt
                                            )
                                        },
                                        onExportPdf = { firm, siteLabel, monthYear, sheetType, rows, totals, svcPct, billAmt ->
                                            viewModel.exportSalarySheetPdf(
                                                context, firm, siteLabel, monthYear, sheetType, rows, totals,
                                                preview = false,
                                                serviceChargePercent = svcPct,
                                                clientBillAmount = billAmt
                                            )
                                        },
                                        isTableMode = userPrefs.sheetsTableMode,
                                        onTableModeChange = onSheetsTableModeChange,
                                        onGenerateSlips = { monthYear, rows, attendance ->
                                            viewModel.generateSlipsFromSheet(monthYear, rows, attendance)
                                        },
                                        onCreateInvoiceFromSheet = { firm, siteLabel, monthYear, sheetType, rows, totals, svcPct ->
                                            val fs = gstSnapshot.settings.forFirm(firm.id, firm.gstNumber)
                                            val clientParty = gstSnapshot.parties.firstOrNull { p ->
                                                (p.firmId.isBlank() || p.firmId == firm.id) &&
                                                    p.name.trim().equals(siteLabel.trim(), ignoreCase = true)
                                            }
                                            val draft = com.example.util.GstBridgeAndAging.buildTaxInvoiceFromSalarySheet(
                                                firm = firm,
                                                firmSettings = fs,
                                                site = siteLabel,
                                                monthKey = monthYear,
                                                workerCount = totals.employeeCount,
                                                totalMandays = rows.sumOf { it.presentDays },
                                                wagesTotal = totals.totalGross,
                                                statutoryTotal = 0.0,
                                                serviceChargePct = svcPct,
                                                gstRatePct = 18.0,
                                                clientParty = clientParty,
                                                todayIso = PayrollFormatters.todayIso(),
                                                isCompliance = sheetType == SalarySheetType.COMPLIANCE
                                            )
                                            gstViewModel.queueInvoiceDraft(draft)
                                            billingHubTab = BillingHubTab.DOCUMENTS
                                            navController.navigate(Routes.GST_BILLING) {
                                                popUpTo(Routes.DASHBOARD) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    )
                                    PayrollHubTab.SLIPS -> SalarySlipsScreen(
                                        slipsState = slipsState,
                                        firms = firms,
                                        selectedFirmId = selectedFirmId,
                                        monthFilter = slipMonthFilter,
                                        onSelectFirm = viewModel::setSelectedFirm,
                                        onMonthFilterChange = viewModel::setSlipMonthFilter,
                                        onGenerateNew = { navController.navigate(Routes.slipGenerator()) },
                                        onPreviewSlip = { slip -> viewModel.exportSlipPdf(context, slip, PdfAction.PREVIEW) },
                                        onShareSlip = { slip -> viewModel.exportSlipPdf(context, slip, PdfAction.SHARE) },
                                        onWhatsAppSlip = { slip -> viewModel.exportSlipPdf(context, slip, PdfAction.WHATSAPP) },
                                        onTogglePaid = viewModel::toggleSlipStatus,
                                        onDeleteSlip = viewModel::deleteSalarySlip,
                                        onMarkSlipsPaidBatch = viewModel::markSlipsPaidBatch,
                                        isTableMode = userPrefs.slipsTableMode,
                                        onTableModeChange = onSlipsTableModeChange,
                                        onOpenBankPayout = { _, _, _ -> payrollHubTab = PayrollHubTab.BANK_PAYOUT }
                                    )
                                    PayrollHubTab.ADVANCES -> AdvancesScreen(
                                        firms = firms,
                                        employees = employeesList,
                                        advances = advances,
                                        initialFirmId = selectedFirmId,
                                        preselectedEmployeeId = null,
                                        isSaving = isSaving,
                                        onBack = { payrollHubTab = PayrollHubTab.SHEETS },
                                        onSaveEntry = { entry -> viewModel.saveAdvanceEntry(entry) },
                                        onDeleteEntry = { id -> viewModel.deleteAdvanceEntry(id) },
                                        onSaveBulkEntries = { entries -> lifecycleViewModel.saveBulkAdvances(entries) }
                                    )
                                    PayrollHubTab.BANK_PAYOUT -> BankPayoutScreen(
                                        firms = firms,
                                        employees = employeesList,
                                        slips = slipsList,
                                        initialFirmId = selectedFirmId,
                                        initialSite = selectedSite,
                                        initialMonthYear = currentMonthKey,
                                        isSaving = isSaving,
                                        onBack = { payrollHubTab = PayrollHubTab.SHEETS },
                                        onOpenEmployeeEdit = { empId -> navController.navigate(Routes.employeeEdit(empId)) },
                                        onExportTemplate = { label, emps -> viewModel.exportBankTemplate(context, label, emps) },
                                        onExportPayout = { firm, monthYear, sheetType, format, rows ->
                                            viewModel.exportBankPayout(context, firm, monthYear, sheetType, format, rows)
                                        },
                                        onImportBankRows = { firmId, rows, onlyFillBlanks, onDone ->
                                            viewModel.importBankDetails(firmId, rows, onlyFillBlanks, onDone)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    composable(Routes.SLIPS) {
                        SalarySlipsScreen(
                            slipsState = slipsState,
                            firms = firms,
                            selectedFirmId = selectedFirmId,
                            monthFilter = slipMonthFilter,
                            onSelectFirm = viewModel::setSelectedFirm,
                            onMonthFilterChange = viewModel::setSlipMonthFilter,
                            onGenerateNew = { navController.navigate(Routes.slipGenerator()) },
                            onPreviewSlip = { slip -> viewModel.exportSlipPdf(context, slip, PdfAction.PREVIEW) },
                            onShareSlip = { slip -> viewModel.exportSlipPdf(context, slip, PdfAction.SHARE) },
                            onWhatsAppSlip = { slip -> viewModel.exportSlipPdf(context, slip, PdfAction.WHATSAPP) },
                            onTogglePaid = viewModel::toggleSlipStatus,
                            onDeleteSlip = viewModel::deleteSalarySlip,
                            onMarkSlipsPaidBatch = viewModel::markSlipsPaidBatch,
                            isTableMode = userPrefs.slipsTableMode,
                            onTableModeChange = onSlipsTableModeChange,
                            onOpenBankPayout = { firmId, site, monthYear ->
                                navController.navigate(Routes.bankPayout(firmId, site, monthYear))
                            }
                        )
                    }

                    composable(Routes.SETTINGS) {
                        val unreturnedPpeCount = remember(ppeIssues) {
                            ppeIssues.filter { it.statusEnum == PpeStatus.ISSUED }.sumOf { it.quantity.coerceAtLeast(1) }
                        }
                        val openHeadcountCount = remember(jobRequisitions) {
                            jobRequisitions.filter { it.statusEnum == RequisitionStatus.OPEN }.sumOf { it.remainingCount }
                        }
                        val pendingBankIssuesCount = remember(slipsList, employeesList) {
                            val empMap = employeesList.associateBy { it.id }
                            slipsList.count { slip ->
                                slip.paymentStatusEnum == com.example.data.model.PaymentStatus.PENDING && run {
                                    val emp = empMap[slip.employeeId]
                                    BankTransferEngine.validateForPayout(
                                        emp?.bankAccountNumber.orEmpty(),
                                        emp?.ifscCode.orEmpty(),
                                        slip.netPay
                                    ) != null
                                }
                            }
                        }
                        SettingsScreen(
                            firms = firms,
                            userEmail = userEmail,
                            isSaving = isSaving,
                            onSaveProfile = viewModel::saveBusinessProfile,
                            onOpenEcrImport = {
                                importHubTab = ImportHubTab.ECR
                                navController.navigate(Routes.ALL_IN_ONE_IMPORT)
                            },
                            onOpenRateSheets = {
                                skillsRatesHubTab = SkillsRatesHubTab.RATE_SHEET
                                navController.navigate(Routes.SKILL_LEVELS)
                            },
                            onOpenDeductions = {
                                navController.navigate(Routes.deductions(defaultFirmIdForCreate, SalarySheetType.COMPLIANCE))
                            },
                            onOpenAdvances = {
                                payrollHubTab = PayrollHubTab.ADVANCES
                                navController.navigate(Routes.SHEETS) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenProfit = {
                                billingHubTab = BillingHubTab.SITE_PROFIT
                                navController.navigate(Routes.GST_BILLING) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenPpeLog = {
                                siteOpsHubTab = SiteOpsHubTab.PPE
                                navController.navigate(Routes.siteCommand(defaultFirmIdForCreate, selectedSite))
                            },
                            onOpenHiringBoard = { navController.navigate(Routes.HIRING_BOARD) },
                            onOpenBankPayout = {
                                payrollHubTab = PayrollHubTab.BANK_PAYOUT
                                navController.navigate(Routes.SHEETS) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenMandaysUpload = {
                                importHubTab = ImportHubTab.ATTENDANCE
                                navController.navigate(Routes.ALL_IN_ONE_IMPORT)
                            },
                            onOpenOtDaysUpload = {
                                importHubTab = ImportHubTab.ATTENDANCE
                                navController.navigate(Routes.ALL_IN_ONE_IMPORT)
                            },
                            onOpenLifecycle = { navController.navigate(Routes.lifecycle(0)) },
                            onOpenHrLetters = { navController.navigate(Routes.hrLetters()) },
                            onOpenGstBilling = {
                                billingHubTab = BillingHubTab.DOCUMENTS
                                navController.navigate(Routes.GST_BILLING) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenRaBills = {
                                billingHubTab = BillingHubTab.RA_BILLS
                                navController.navigate(Routes.GST_BILLING) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenClraRegisters = {
                                complianceHubTab = ComplianceHubTab.CLRA
                                navController.navigate(Routes.COMPLIANCE_VAULT)
                            },
                            onOpenChallan = {
                                complianceHubTab = ComplianceHubTab.CHALLAN
                                navController.navigate(Routes.COMPLIANCE_VAULT)
                            },
                            onOpenComplianceVault = {
                                complianceHubTab = ComplianceHubTab.VAULT
                                navController.navigate(Routes.COMPLIANCE_VAULT)
                            },
                            onOpenBonusGratuity = {
                                complianceHubTab = ComplianceHubTab.BONUS
                                navController.navigate(Routes.COMPLIANCE_VAULT)
                            },
                            onOpenSiteIncidents = {
                                siteOpsHubTab = SiteOpsHubTab.SAFETY
                                navController.navigate(Routes.siteCommand(defaultFirmIdForCreate, selectedSite))
                            },
                            onOpenPcAccess = { navController.navigate(Routes.PC_ACCESS) },
                            onOpenAllInOneImport = {
                                importHubTab = ImportHubTab.ALL_IN_ONE
                                navController.navigate(Routes.ALL_IN_ONE_IMPORT)
                            },
                            onOpenSkillLevels = {
                                skillsRatesHubTab = SkillsRatesHubTab.SKILLS
                                navController.navigate(Routes.SKILL_LEVELS)
                            },
                            onOpenActualRates = {
                                navController.navigate(Routes.rateSheets(defaultFirmIdForCreate, SalarySheetType.ACTUAL, selectedSite))
                            },
                            onOpenComplianceRates = {
                                navController.navigate(Routes.rateSheets(defaultFirmIdForCreate, SalarySheetType.COMPLIANCE, selectedSite))
                            },
                            skillLevelsCount = skillLevels.size,
                            unreturnedPpeCount = unreturnedPpeCount,
                            openHeadcountCount = openHeadcountCount,
                            pendingBankIssuesCount = pendingBankIssuesCount,
                            pendingLifecycleCount = remember(employeesList, exitSettlements) {
                                val portalPending = employeesList.count { emp ->
                                    (emp.statusEnum == EmploymentStatus.INACTIVE || emp.dateOfExit.isNotBlank()) &&
                                        ((emp.uanNumber.isNotBlank() && !emp.epfoExitMarked) ||
                                            (emp.esiNumber.isNotBlank() && !emp.esicExitMarked))
                                }
                                portalPending + exitSettlements.count { it.statusEnum == SettlementStatus.PENDING }
                            },
                            overdueRaBillsCount = remember(raBills) {
                                raBills.count { it.effectiveStatus() == RaBillStatus.OVERDUE }
                            },
                            gstAlertCount = gstKpis.overdueCount + gstKpis.lowStockCount,
                            expiringComplianceCount = remember(complianceRecords) {
                                complianceRecords.count {
                                    val eff = LifecycleAndStatutoryEngine.effectiveComplianceStatus(it)
                                    eff == ComplianceRecordStatus.EXPIRING || eff == ComplianceRecordStatus.EXPIRED
                                }
                            },
                            openIncidentsCount = remember(siteIncidents) {
                                siteIncidents.count { it.statusEnum != IncidentStatus.CLOSED }
                            },
                            pendingPcCount = pendingPcSessions.size,
                            pcAccessEnabled = pcConfig?.enabled ?: true,
                            onSignOut = {
                                signOutUser(
                                    credentialManager = credentialManager,
                                    scope = scope
                                )
                            },
                            updateConfig = updateConfig,
                            updateState = updateState,
                            onSaveUpdateConfig = updater::saveConfig,
                            onCheckForUpdates = { updater.checkForUpdates(manual = true) },
                            onCancelUpdateCheck = updater::cancelCheck,
                            onOpenUpdateDialog = updater::reopenDialog,
                            onCleanSiteTypos = { viewModel.cleanSiteTyposAndVerifyFirms(manual = true) },
                            onAddFirm = { profile, fs, done ->
                                viewModel.saveBusinessProfile(profile.id, profile) {
                                    gstViewModel.saveFirmSettings(profile.id, fs)
                                    done()
                                }
                            },
                            onDeleteFirm = { firmId, companyName, onDeleted ->
                                viewModel.deleteBusinessProfile(firmId, companyName, onDeleted)
                            },
                            themeMode = userPrefs.themeMode,
                            onThemeModeChange = onThemeModeChange,
                            localBackupBusy = localBackupBusy,
                            localBackupIncludePhotos = localBackupIncludePhotos,
                            onLocalBackupIncludePhotosChange = { localBackupIncludePhotos = it },
                            onBuildLocalBackupJson = {
                                LocalBackupManager.buildBackupJson(
                                    userEmail = userEmail,
                                    firms = firms,
                                    skillLevels = skillLevels,
                                    deductionConfigs = deductionConfigs,
                                    employees = employeesList,
                                    attendance = attendanceRecords,
                                    salarySlips = slipsList,
                                    advances = advances,
                                    siteExpenses = siteExpenses,
                                    monthlyBillings = monthlyBillings,
                                    employeeDocs = employeeDocs,
                                    gstSnapshot = gstSnapshot,
                                    gstRepo = localGstBackupRepo,
                                    includePhotos = localBackupIncludePhotos
                                )
                            },
                            onShareLocalBackup = {
                                localBackupBusy = true
                                scope.launch {
                                    val (json, count) = LocalBackupManager.buildBackupJson(
                                        userEmail = userEmail,
                                        firms = firms,
                                        skillLevels = skillLevels,
                                        deductionConfigs = deductionConfigs,
                                        employees = employeesList,
                                        attendance = attendanceRecords,
                                        salarySlips = slipsList,
                                        advances = advances,
                                        siteExpenses = siteExpenses,
                                        monthlyBillings = monthlyBillings,
                                        employeeDocs = employeeDocs,
                                        gstSnapshot = gstSnapshot,
                                        gstRepo = localGstBackupRepo,
                                        includePhotos = localBackupIncludePhotos
                                    )
                                    val fileName = LocalBackupManager.suggestedFileName()
                                    val res = LocalBackupManager.shareBackupFile(context, json, fileName)
                                    if (res.isSuccess) {
                                        LocalBackupManager.recordBackupSaved(
                                            context,
                                            json.toByteArray(Charsets.UTF_8).size.toLong(),
                                            count
                                        )
                                    } else {
                                        snackbarHostState.showSnackbar(res.exceptionOrNull()?.message ?: "Could not share backup.")
                                    }
                                    localBackupBusy = false
                                }
                            },
                            onRestoreLocalBackup = { preview, onDone ->
                                localBackupBusy = true
                                scope.launch {
                                    val existingAttIds = attendanceRecords.map { it.id }.filter { it.isNotBlank() }.toSet()
                                    val res = LocalBackupManager.restoreBackup(
                                        userId = currentUserId,
                                        preview = preview,
                                        repo = aiBriefingRepo,
                                        gstRepo = localGstBackupRepo,
                                        existingAttendanceIds = existingAttIds
                                    )
                                    localBackupBusy = false
                                    onDone()
                                    snackbarHostState.showSnackbar(
                                        res.fold(
                                            onSuccess = { n -> "Restored $n records safely from local backup." },
                                            onFailure = { e -> e.message ?: "Backup restore failed." }
                                        )
                                    )
                                }
                            },
                            onLocalBackupMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                        )
                    }

                    composable(Routes.ECR_IMPORT) {
                        EcrImportScreen(
                            firms = firms,
                            initialFirmId = defaultFirmIdForCreate,
                            existingEmployees = employeesList,
                            isSaving = isSaving,
                            onBack = { navController.popBackStack() },
                            onImport = { firm, siteLocation, entries, mergeDupes, useWages ->
                                viewModel.importEcrEntries(
                                    targetFirm = firm,
                                    targetSiteLocation = siteLocation,
                                    entries = entries,
                                    updateDuplicates = mergeDupes,
                                    importGrossWagesAsBase = useWages
                                ) {
                                    viewModel.setSelectedFirm(firm.id)
                                    navController.navigate(Routes.EMPLOYEES) {
                                        popUpTo(Routes.DASHBOARD) { saveState = true }
                                        launchSingleTop = true
                                    }
                                }
                            }
                        )
                    }

                    composable(
                        route = Routes.RATE_SHEETS,
                        arguments = listOf(
                            navArgument("firmId") { type = NavType.StringType; defaultValue = DefaultFirms.UTILITY_ID },
                            navArgument("site") { type = NavType.StringType; defaultValue = DefaultSites.ALL_SITES },
                            navArgument("sheetType") { type = NavType.StringType; defaultValue = SalarySheetType.ACTUAL.name }
                        )
                    ) { backStack ->
                        val firmArg = backStack.arguments?.getString("firmId")?.let { Uri.decode(it) } ?: defaultFirmIdForCreate
                        val siteArg = backStack.arguments?.getString("site")?.let { Uri.decode(it) } ?: DefaultSites.ALL_SITES
                        val typeArg = SalarySheetType.fromRaw(backStack.arguments?.getString("sheetType"))
                        RateSheetScreen(
                            firms = firms,
                            initialFirmId = firmArg,
                            initialSite = siteArg,
                            initialSheetType = typeArg,
                            employees = employeesList,
                            skillLevels = skillLevels,
                            isSaving = isSaving,
                            onBack = { navController.popBackStack() },
                            onExportTemplate = { firm, sheetType, site ->
                                viewModel.exportRateTemplate(context, firm, sheetType, site)
                            },
                            onImportRates = { firm, sheetType, rows, site ->
                                viewModel.importRateSheet(firm, sheetType, rows, site) {
                                    // Stay on RateSheetScreen after save
                                }
                            }
                        )
                    }

                    composable(
                        route = Routes.DEDUCTIONS,
                        arguments = listOf(
                            navArgument("firmId") { type = NavType.StringType; defaultValue = DefaultFirms.UTILITY_ID },
                            navArgument("sheetType") { type = NavType.StringType; defaultValue = SalarySheetType.COMPLIANCE.name }
                        )
                    ) { backStack ->
                        val firmArg = backStack.arguments?.getString("firmId") ?: defaultFirmIdForCreate
                        val typeArg = SalarySheetType.fromRaw(backStack.arguments?.getString("sheetType"))
                        DeductionConfigScreen(
                            firms = firms,
                            initialFirmId = firmArg,
                            initialSheetType = typeArg,
                            configs = deductionConfigs,
                            isSaving = isSaving,
                            onBack = { navController.popBackStack() },
                            onSave = { config ->
                                viewModel.saveDeductionConfig(config) {
                                    // Stay on DeductionConfigScreen after save
                                }
                            }
                        )
                    }

                    composable(
                        route = Routes.EMPLOYEE_DETAIL,
                        arguments = listOf(navArgument("employeeId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val empId = backStackEntry.arguments?.getString("employeeId").orEmpty()
                        val employee = employeesList.firstOrNull { it.id == empId }
                        val empSlips = slipsList.filter { it.employeeId == empId }
                        val empDocs = employeeDocs.filter { it.employeeId == empId }
                        EmployeeDetailScreen(
                            employee = employee,
                            firms = firms,
                            skillLevels = skillLevels,
                            slips = empSlips,
                            advances = advances,
                            employeeDocs = empDocs,
                            ppeIssues = ppeIssues.filter { it.employeeId == empId },
                            onBack = { navController.popBackStack() },
                            onEdit = { navController.navigate(Routes.employeeEdit(empId)) },
                            onTogglePin = viewModel::toggleEmployeePinned,
                            onGenerateSlip = { navController.navigate(Routes.slipGenerator(empId)) },
                            onOpenAdvances = { navController.navigate(Routes.advances(empId)) },
                            onOpenPpeLog = { navController.navigate(Routes.ppeLog(empId)) },
                            onOpenLifecycle = { navController.navigate(Routes.lifecycle(2)) },
                            onOpenHrLetters = { navController.navigate(Routes.hrLetters(empId)) },
                            onSaveEmployee = viewModel::saveEmployee,
                            onAddSiteToFirm = viewModel::addSiteToFirm,
                            onSaveDoc = { docType, b64 -> viewModel.saveEmployeeDoc(empId, docType, b64) },
                            onDeleteDoc = { docType -> viewModel.deleteEmployeeDoc(empId, docType) },
                            onApplyOcrFields = { fields -> viewModel.applyOcrFieldsToEmployee(empId, fields) },
                            onShareSlip = { slip -> viewModel.exportSlipPdf(context, slip, PdfAction.SHARE) },
                            onPreviewSlip = { slip -> viewModel.exportSlipPdf(context, slip, PdfAction.PREVIEW) }
                        )
                    }

                    composable(Routes.EMPLOYEE_ADD) {
                        val candidateForHire = pendingHireCandidate
                        var pendingNewEmpBreakup by remember { mutableStateOf<com.example.data.model.ComplianceWageBreakup?>(null) }
                        EmployeeFormScreen(
                            firms = firms,
                            defaultFirmId = defaultFirmIdForCreate,
                            existingEmployee = null,
                            existingEmployees = employeesList,
                            skillLevels = skillLevels,
                            customComponents = remember(deductionConfigs, defaultFirmIdForCreate) {
                                val docId = com.example.data.model.DeductionConfig.docIdFor(defaultFirmIdForCreate, SalarySheetType.COMPLIANCE)
                                deductionConfigs.firstOrNull { it.id == docId }?.customComponentsList().orEmpty()
                            },
                            prefillCandidate = candidateForHire,
                            suggestedEmpCode = remember(employeesList, defaultFirmIdForCreate, firms) {
                                val f = firms.firstOrNull { it.id == defaultFirmIdForCreate }
                                PayrollFormatters.generateNextEmpCodeForFirm(
                                    allEmployees = employeesList,
                                    firmId = defaultFirmIdForCreate,
                                    firmShortCode = f?.shortCode.orEmpty(),
                                    firmName = f?.companyName.orEmpty()
                                )
                            },
                            isSaving = isSaving,
                            onAddSiteToFirm = viewModel::addSiteToFirm,
                            onSaveBreakup = { bk -> pendingNewEmpBreakup = bk },
                            onBack = {
                                pendingHireCandidate = null
                                navController.popBackStack()
                            },
                            onSave = { emp ->
                                viewModel.saveEmployee(emp) { savedId ->
                                    pendingNewEmpBreakup?.takeIf { it.isConfigured }?.let { bk ->
                                        viewModel.saveEmployeeComplianceBreakup(savedId, bk)
                                    }
                                    if (candidateForHire != null) {
                                        viewModel.markCandidateHired(candidateForHire, savedId)
                                        pendingHireCandidate = null
                                    }
                                    // Stay on EmployeeFormScreen for the saved record unless user taps Back
                                    navController.navigate(Routes.employeeEdit(savedId)) {
                                        popUpTo(Routes.EMPLOYEE_ADD) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onSaveWithDocs = { emp, uploads, deletes ->
                                viewModel.saveEmployee(emp) { savedId ->
                                    pendingNewEmpBreakup?.takeIf { it.isConfigured }?.let { bk ->
                                        viewModel.saveEmployeeComplianceBreakup(savedId, bk)
                                    }
                                    uploads.forEach { (docType, base64) ->
                                        viewModel.saveEmployeeDoc(savedId, docType, base64)
                                    }
                                    deletes.forEach { docType ->
                                        viewModel.deleteEmployeeDoc(savedId, docType)
                                    }
                                    if (candidateForHire != null) {
                                        viewModel.markCandidateHired(candidateForHire, savedId)
                                        pendingHireCandidate = null
                                    }
                                    // Stay on EmployeeFormScreen for the saved record unless user taps Back
                                    navController.navigate(Routes.employeeEdit(savedId)) {
                                        popUpTo(Routes.EMPLOYEE_ADD) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onImportCsv = { firm, siteLocation, entries, mergeDupes, useWages ->
                                viewModel.importEcrEntries(
                                    targetFirm = firm,
                                    targetSiteLocation = siteLocation,
                                    entries = entries,
                                    updateDuplicates = mergeDupes,
                                    importGrossWagesAsBase = useWages
                                ) {
                                    viewModel.setSelectedFirm(firm.id)
                                    navController.navigate(Routes.EMPLOYEES) {
                                        popUpTo(Routes.DASHBOARD) { saveState = true }
                                        launchSingleTop = true
                                    }
                                }
                            }
                        )
                    }

                    composable(
                        route = Routes.EMPLOYEE_EDIT,
                        arguments = listOf(navArgument("employeeId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val empId = backStackEntry.arguments?.getString("employeeId").orEmpty()
                        val employee = employeesList.firstOrNull { it.id == empId }
                        val empDocs = employeeDocs.filter { it.employeeId == empId }
                        var pendingEditBreakup by remember(empId) { mutableStateOf<com.example.data.model.ComplianceWageBreakup?>(null) }
                        EmployeeFormScreen(
                            firms = firms,
                            defaultFirmId = defaultFirmIdForCreate,
                            existingEmployee = employee,
                            existingEmployees = employeesList,
                            existingDocs = empDocs,
                            skillLevels = skillLevels,
                            initialComplianceBreakup = employee?.let { empCompBreakups[it.id] ?: skillLevels.firstOrNull { sk -> sk.id == it.skillLevelId }?.complianceBreakup },
                            customComponents = remember(deductionConfigs, employee?.firmId, defaultFirmIdForCreate) {
                                val fid = employee?.firmId?.takeIf { it.isNotBlank() } ?: defaultFirmIdForCreate
                                val docId = com.example.data.model.DeductionConfig.docIdFor(fid, SalarySheetType.COMPLIANCE)
                                deductionConfigs.firstOrNull { it.id == docId }?.customComponentsList().orEmpty()
                            },
                            suggestedEmpCode = remember(employeesList, employee?.firmId, defaultFirmIdForCreate, firms) {
                                val targetFid = employee?.firmId?.takeIf { it.isNotBlank() } ?: defaultFirmIdForCreate
                                val f = firms.firstOrNull { it.id == targetFid }
                                PayrollFormatters.generateNextEmpCodeForFirm(
                                    allEmployees = employeesList,
                                    firmId = targetFid,
                                    firmShortCode = f?.shortCode.orEmpty(),
                                    firmName = f?.companyName.orEmpty()
                                )
                            },
                            isSaving = isSaving,
                            onAddSiteToFirm = viewModel::addSiteToFirm,
                            onSaveBreakup = { bk -> pendingEditBreakup = bk },
                            onBack = { navController.popBackStack() },
                            onSave = { emp ->
                                viewModel.saveEmployee(emp) { savedId ->
                                    pendingEditBreakup?.let { bk ->
                                        viewModel.saveEmployeeComplianceBreakup(savedId, bk)
                                    }
                                    // Stay on EmployeeFormScreen after save
                                }
                            },
                            onSaveWithDocs = { emp, uploads, deletes ->
                                viewModel.saveEmployee(emp) { savedId ->
                                    pendingEditBreakup?.let { bk ->
                                        viewModel.saveEmployeeComplianceBreakup(savedId, bk)
                                    }
                                    uploads.forEach { (docType, base64) ->
                                        viewModel.saveEmployeeDoc(savedId, docType, base64)
                                    }
                                    deletes.forEach { docType ->
                                        viewModel.deleteEmployeeDoc(savedId, docType)
                                    }
                                    // Stay on EmployeeFormScreen after save
                                }
                            },
                            onDelete = {
                                viewModel.deleteEmployee(empId) {
                                    navController.popBackStack(Routes.EMPLOYEES, inclusive = false)
                                }
                            }
                        )
                    }

                    composable(
                        route = Routes.SLIP_GENERATOR,
                        arguments = listOf(
                            navArgument("employeeId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        )
                    ) { backStackEntry ->
                        val preselectedId = backStackEntry.arguments?.getString("employeeId")
                        SalarySlipGeneratorScreen(
                            employees = employeesList,
                            firms = firms,
                            initialFirmId = if (preselectedId != null) DefaultFirms.ALL_FIRMS_ID else selectedFirmId,
                            initialSite = if (preselectedId != null) DefaultSites.ALL_SITES else selectedSite,
                            preselectedEmployeeId = preselectedId,
                            deductionConfigs = deductionConfigs,
                            attendanceRecords = attendanceRecords,
                            advances = advances,
                            empCompBreakups = empCompBreakups,
                            skillLevels = skillLevels,
                            isSaving = isSaving,
                            onBack = { navController.popBackStack() },
                            onAddEmployeeFirst = {
                                navController.navigate(Routes.EMPLOYEE_ADD) {
                                    popUpTo(Routes.SLIP_GENERATOR) { inclusive = true }
                                }
                            },
                            onOpenRateSync = { firmId, sheetType ->
                                navController.navigate(Routes.rateSheets(firmId, sheetType))
                            },
                            onSaveAndExport = { slip, action ->
                                viewModel.saveSalarySlip(context, slip, action) {
                                    // Stay on SalarySlipGeneratorScreen after save/export
                                }
                            }
                        )
                    }

                    composable(
                        route = Routes.ADVANCES,
                        arguments = listOf(
                            navArgument("employeeId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        )
                    ) { backStackEntry ->
                        val preEmpId = backStackEntry.arguments?.getString("employeeId")
                        AdvancesScreen(
                            firms = firms,
                            employees = employeesList,
                            advances = advances,
                            initialFirmId = selectedFirmId,
                            preselectedEmployeeId = preEmpId,
                            isSaving = isSaving,
                            onBack = { navController.popBackStack() },
                            onSaveEntry = { entry -> viewModel.saveAdvanceEntry(entry) },
                            onDeleteEntry = { id -> viewModel.deleteAdvanceEntry(id) },
                            onSaveBulkEntries = { entries -> lifecycleViewModel.saveBulkAdvances(entries) }
                        )
                    }

                    composable(Routes.CHALLAN) {
                        ChallanSummaryScreen(
                            firms = firms,
                            slips = slipsList,
                            initialFirmId = selectedFirmId,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.SITE_PROFIT) {
                        SiteProfitScreen(
                            firms = firms,
                            employees = employeesList,
                            slips = slipsList,
                            monthlyBillings = monthlyBillings,
                            siteExpenses = siteExpenses,
                            initialFirmId = selectedFirmId,
                            initialSite = selectedSite,
                            isSaving = isSaving,
                            onBack = { navController.popBackStack() },
                            onSaveExpense = { exp -> viewModel.saveSiteExpense(exp) },
                            onDeleteExpense = { id -> viewModel.deleteSiteExpense(id) }
                        )
                    }

                    composable(
                        route = Routes.PPE_LOG,
                        arguments = listOf(
                            navArgument("employeeId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        )
                    ) { backStackEntry ->
                        val preEmpId = backStackEntry.arguments?.getString("employeeId")
                        PpeLogScreen(
                            firms = firms,
                            employees = employeesList,
                            issues = ppeIssues,
                            initialFirmId = selectedFirmId,
                            preselectedEmployeeId = preEmpId,
                            isSaving = isSaving,
                            onBack = { navController.popBackStack() },
                            onSaveIssue = { issue -> viewModel.savePpeIssue(issue) },
                            onDeleteIssue = { id -> viewModel.deletePpeIssue(id) }
                        )
                    }

                    composable(Routes.HIRING_BOARD) {
                        HiringBoardScreen(
                            firms = firms,
                            requisitions = jobRequisitions,
                            candidates = candidates,
                            skillLevels = skillLevels,
                            initialFirmId = selectedFirmId,
                            isSaving = isSaving,
                            onBack = { navController.popBackStack() },
                            onSaveRequisition = { req -> viewModel.saveJobRequisition(req) },
                            onDeleteRequisition = { id -> viewModel.deleteJobRequisition(id) },
                            onSaveCandidate = { cand -> viewModel.saveCandidate(cand) },
                            onDeleteCandidate = { id -> viewModel.deleteCandidate(id) },
                            onHireCandidateToCrew = { cand ->
                                pendingHireCandidate = cand
                                navController.navigate(Routes.EMPLOYEE_ADD)
                            }
                        )
                    }

                    composable(
                        route = Routes.SITE_COMMAND,
                        arguments = listOf(
                            navArgument("firmId") { type = NavType.StringType; defaultValue = DefaultFirms.UTILITY_ID },
                            navArgument("site") { type = NavType.StringType; defaultValue = DefaultSites.ALL_SITES }
                        )
                    ) { backStackEntry ->
                        val firmArg = backStackEntry.arguments?.getString("firmId")?.let { Uri.decode(it) } ?: defaultFirmIdForCreate
                        val siteArg = backStackEntry.arguments?.getString("site")?.let { Uri.decode(it) } ?: DefaultSites.ALL_SITES
                        val firmObj = firms.firstOrNull { it.id == firmArg } ?: firms.firstOrNull() ?: DefaultFirms.list.first()
                        val unretPpe = remember(ppeIssues) { ppeIssues.count { it.statusEnum == PpeStatus.ISSUED } }
                        val openInc = remember(siteIncidents) { siteIncidents.count { it.statusEnum != IncidentStatus.CLOSED } }
                        val showPpeTab = com.example.util.GstBridgeAndAging.shouldShowOptionalModule(ppeIssues.size, siteOpsShowPpe || siteOpsHubTab == SiteOpsHubTab.PPE)
                        val showSafetyTab = com.example.util.GstBridgeAndAging.shouldShowOptionalModule(siteIncidents.size, siteOpsShowSafety || siteOpsHubTab == SiteOpsHubTab.SAFETY)
                        val visibleSiteTabs = buildList {
                            add(HubTabItem(SiteOpsHubTab.OVERVIEW.key, SiteOpsHubTab.OVERVIEW.label))
                            if (showPpeTab) add(HubTabItem(SiteOpsHubTab.PPE.key, SiteOpsHubTab.PPE.label, badgeCount = unretPpe))
                            if (showSafetyTab) add(HubTabItem(SiteOpsHubTab.SAFETY.key, SiteOpsHubTab.SAFETY.label, badgeCount = openInc, isAlertBadge = openInc > 0))
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            HubTabStrip(
                                tabs = visibleSiteTabs,
                                selectedId = siteOpsHubTab.key,
                                onSelect = { key ->
                                    haptics.tap()
                                    siteOpsHubTab = SiteOpsHubTab.entries.firstOrNull { it.key == key } ?: SiteOpsHubTab.OVERVIEW
                                },
                                testTagPrefix = "site_ops_hub_tab"
                            )
                            if (!showPpeTab || !showSafetyTab) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (!showPpeTab) {
                                        androidx.compose.material3.AssistChip(
                                            onClick = { siteOpsShowPpe = true; siteOpsHubTab = SiteOpsHubTab.PPE },
                                            label = { Text("+ PPE Log") }
                                        )
                                    }
                                    if (!showSafetyTab) {
                                        androidx.compose.material3.AssistChip(
                                            onClick = { siteOpsShowSafety = true; siteOpsHubTab = SiteOpsHubTab.SAFETY },
                                            label = { Text("+ HSE Safety") }
                                        )
                                    }
                                }
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                when (siteOpsHubTab) {
                                    SiteOpsHubTab.OVERVIEW -> SiteCommandCenterScreen(
                                        firm = firmObj,
                                        siteLocation = siteArg,
                                        employees = employeesList,
                                        attendanceRecords = attendanceRecords,
                                        slips = slipsList,
                                        deductionConfigs = deductionConfigs,
                                        advances = advances,
                                        monthlyBillings = monthlyBillings,
                                        siteExpenses = siteExpenses,
                                        ppeIssues = ppeIssues,
                                        jobRequisitions = jobRequisitions,
                                        onBack = { navController.popBackStack() },
                                        onOpenCrew = { fId, site ->
                                            viewModel.setSelectedFirm(fId)
                                            viewModel.setSelectedSite(site)
                                            viewModel.setEmployeeFilter(EmployeeFilter.ACTIVE)
                                            navController.navigate(Routes.EMPLOYEES)
                                        },
                                        onOpenRateSheets = { fId, site, sheetType ->
                                            skillsRatesHubTab = SkillsRatesHubTab.RATE_SHEET
                                            navController.navigate(Routes.rateSheets(fId, sheetType, site))
                                        },
                                        onOpenAttendanceUpload = { fId, site, monthYear, mode ->
                                            navController.navigate(Routes.attendanceUpload(fId, monthYear, mode, site))
                                        },
                                        onOpenSalarySheets = { fId, site ->
                                            viewModel.setSelectedFirm(fId)
                                            viewModel.setSelectedSite(site)
                                            payrollHubTab = PayrollHubTab.SHEETS
                                            navController.navigate(Routes.SHEETS)
                                        },
                                        onOpenSlips = { fId, site, monthYear ->
                                            viewModel.setSelectedFirm(fId)
                                            viewModel.setSelectedSite(site)
                                            viewModel.setSlipMonthFilter(monthYear)
                                            payrollHubTab = PayrollHubTab.SLIPS
                                            navController.navigate(Routes.SHEETS)
                                        },
                                        onOpenSlipGenerator = { fId, site ->
                                            viewModel.setSelectedFirm(fId)
                                            viewModel.setSelectedSite(site)
                                            navController.navigate(Routes.slipGenerator())
                                        },
                                        onOpenBankPayout = { fId, site, monthYear ->
                                            navController.navigate(Routes.bankPayout(fId, site, monthYear))
                                        },
                                        onOpenAdvances = {
                                            payrollHubTab = PayrollHubTab.ADVANCES
                                            navController.navigate(Routes.SHEETS)
                                        },
                                        onOpenSiteProfit = {
                                            billingHubTab = BillingHubTab.SITE_PROFIT
                                            navController.navigate(Routes.GST_BILLING)
                                        },
                                        onOpenPpeLog = { siteOpsHubTab = SiteOpsHubTab.PPE },
                                        onOpenHiringBoard = { navController.navigate(Routes.HIRING_BOARD) },
                                        onOpenEmployee = { empId -> navController.navigate(Routes.employeeDetail(empId)) }
                                    )
                                    SiteOpsHubTab.PPE -> PpeLogScreen(
                                        firms = firms,
                                        employees = employeesList,
                                        issues = ppeIssues,
                                        initialFirmId = firmArg,
                                        preselectedEmployeeId = null,
                                        isSaving = isSaving,
                                        onBack = { siteOpsHubTab = SiteOpsHubTab.OVERVIEW },
                                        onSaveIssue = { issue -> viewModel.savePpeIssue(issue) },
                                        onDeleteIssue = { id -> viewModel.deletePpeIssue(id) }
                                    )
                                    SiteOpsHubTab.SAFETY -> ModuleScaffold(title = "Site Safety & HSE Register", onBack = { siteOpsHubTab = SiteOpsHubTab.OVERVIEW }) {
                                        SiteIncidentsScreen(
                                            firms = firms,
                                            employees = employeesList,
                                            incidents = siteIncidents,
                                            onSaveIncident = lifecycleViewModel::saveSiteIncident,
                                            onDeleteIncident = lifecycleViewModel::deleteSiteIncident
                                        )
                                    }
                                }
                            }
                        }
                    }

                    composable(
                        route = Routes.BANK_PAYOUT,
                        arguments = listOf(
                            navArgument("firmId") {
                                type = NavType.StringType
                                defaultValue = DefaultFirms.UTILITY_ID
                            },
                            navArgument("site") {
                                type = NavType.StringType
                                defaultValue = DefaultSites.ALL_SITES
                            },
                            navArgument("monthYear") {
                                type = NavType.StringType
                                defaultValue = PayrollFormatters.currentMonthYear()
                            }
                        )
                    ) { backStackEntry ->
                        val firmArg = backStackEntry.arguments?.getString("firmId")?.let { Uri.decode(it) } ?: selectedFirmId
                        val siteArg = backStackEntry.arguments?.getString("site")?.let { Uri.decode(it) } ?: DefaultSites.ALL_SITES
                        val monthArg = backStackEntry.arguments?.getString("monthYear")?.let { Uri.decode(it) } ?: PayrollFormatters.currentMonthYear()
                        BankPayoutScreen(
                            firms = firms,
                            employees = employeesList,
                            slips = slipsList,
                            initialFirmId = firmArg,
                            initialSite = siteArg,
                            initialMonthYear = monthArg,
                            isSaving = isSaving,
                            onBack = { navController.popBackStack() },
                            onOpenEmployeeEdit = { empId -> navController.navigate(Routes.employeeEdit(empId)) },
                            onExportTemplate = { label, emps -> viewModel.exportBankTemplate(context, label, emps) },
                            onExportPayout = { firm, monthYear, sheetType, format, rows ->
                                viewModel.exportBankPayout(context, firm, monthYear, sheetType, format, rows)
                            },
                            onImportBankRows = { firmId, rows, onlyFillBlanks, onDone ->
                                viewModel.importBankDetails(firmId, rows, onlyFillBlanks, onDone)
                            }
                        )
                    }

                    composable(
                        route = Routes.ATTENDANCE_UPLOAD,
                        arguments = listOf(
                            navArgument("firmId") {
                                type = NavType.StringType
                                defaultValue = DefaultFirms.UTILITY_ID
                            },
                            navArgument("site") {
                                type = NavType.StringType
                                defaultValue = DefaultSites.ALL_SITES
                            },
                            navArgument("monthYear") {
                                type = NavType.StringType
                                defaultValue = PayrollFormatters.currentMonthYear()
                            },
                            navArgument("mode") {
                                type = NavType.StringType
                                defaultValue = AttendanceUploadMode.MANDAYS.name
                            }
                        )
                    ) { backStackEntry ->
                        val firmArg = backStackEntry.arguments?.getString("firmId")?.let { Uri.decode(it) } ?: defaultFirmIdForCreate
                        val siteArg = backStackEntry.arguments?.getString("site")?.let { Uri.decode(it) } ?: DefaultSites.ALL_SITES
                        val monthArg = backStackEntry.arguments?.getString("monthYear")?.let { Uri.decode(it) } ?: PayrollFormatters.currentMonthYear()
                        val modeArg = AttendanceUploadMode.fromRaw(backStackEntry.arguments?.getString("mode"))
                        AttendanceUploadScreen(
                            firms = firms,
                            employees = employeesList,
                            attendanceRecords = attendanceRecords,
                            deductionConfigs = deductionConfigs,
                            initialFirmId = firmArg,
                            initialSite = siteArg,
                            initialMonthYear = monthArg,
                            initialMode = modeArg,
                            isSaving = isSaving,
                            onBack = { navController.popBackStack() },
                            onExportTemplate = { firm, monthYear, mode, site ->
                                viewModel.exportAttendanceTemplate(context, firm, monthYear, mode, site)
                            },
                            onImportAttendance = { firm, monthYear, mode, rows, treatAmbiguousAsHours, site, onDone ->
                                viewModel.importAttendanceUpload(
                                    firm = firm,
                                    monthYear = monthYear,
                                    mode = mode,
                                    rows = rows,
                                    treatAmbiguousOtAsHours = treatAmbiguousAsHours,
                                    siteLocation = site,
                                    onComplete = onDone
                                )
                            }
                        )
                    }

                    composable(
                        route = Routes.LIFECYCLE,
                        arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 })
                    ) { entry ->
                        val initTab = entry.arguments?.getInt("tab") ?: 0
                        ModuleScaffold(title = "Lifecycle & F&F Hub", onBack = { navController.popBackStack() }) {
                            LifecycleHubScreen(
                                firms = firms,
                                employees = employeesList,
                                advances = advances,
                                ppeIssues = ppeIssues,
                                transfers = transfers,
                                settlements = exitSettlements,
                                skillLevels = skillLevels,
                                initialTab = initTab,
                                onTransferEmployee = lifecycleViewModel::transferEmployee,
                                onTogglePortalExit = lifecycleViewModel::togglePortalExit,
                                onSaveSettlement = lifecycleViewModel::saveExitSettlement,
                                onDeleteSettlement = lifecycleViewModel::deleteExitSettlement,
                                onOpenEmployee = { id -> navController.navigate(Routes.employeeDetail(id)) },
                                onOpenAddEmployee = { navController.navigate(Routes.EMPLOYEE_ADD) },
                                onOpenHrLetters = { id, type -> navController.navigate(Routes.hrLetters(id, type)) },
                                onSaveEmployee = viewModel::saveEmployee,
                                onAddSiteToFirm = viewModel::addSiteToFirm
                            )
                        }
                    }

                    composable(Routes.GST_BILLING) {
                        val overdueRaCount = remember(raBills) {
                            val today = PayrollFormatters.todayIso()
                            raBills.count { it.statusEnum != RaBillStatus.PAID && it.dueDate.isNotBlank() && it.dueDate < today }
                        }
                        val overdueInvCount = remember(gstKpis) { gstKpis.overdueCount + gstKpis.lowStockCount }
                        Column(modifier = Modifier.fillMaxSize()) {
                            HubTabStrip(
                                tabs = listOf(
                                    HubTabItem(BillingHubTab.DOCUMENTS.key, BillingHubTab.DOCUMENTS.label, badgeCount = overdueInvCount, isAlertBadge = overdueInvCount > 0),
                                    HubTabItem(BillingHubTab.RA_BILLS.key, BillingHubTab.RA_BILLS.label, badgeCount = overdueRaCount, isAlertBadge = overdueRaCount > 0),
                                    HubTabItem(BillingHubTab.SITE_PROFIT.key, BillingHubTab.SITE_PROFIT.label)
                                ),
                                selectedId = billingHubTab.key,
                                onSelect = { key ->
                                    haptics.tap()
                                    billingHubTab = BillingHubTab.entries.firstOrNull { it.key == key } ?: BillingHubTab.DOCUMENTS
                                },
                                testTagPrefix = "billing_hub_tab"
                            )
                            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                when (billingHubTab) {
                                    BillingHubTab.DOCUMENTS -> GstBillingScreen(
                                        viewModel = gstViewModel,
                                        snapshot = gstSnapshot,
                                        selectedTab = gstSelectedTab,
                                        firms = firms,
                                        salarySlips = slipsList,
                                        currentMonthKey = currentMonthKey,
                                        isBusy = gstIsBusy,
                                        pendingDraft = gstPendingDraft,
                                        onConsumePendingDraft = gstViewModel::consumeInvoiceDraft,
                                        onAddFirm = { profile, fs, done ->
                                            viewModel.saveBusinessProfile(profile.id, profile) {
                                                gstViewModel.saveFirmSettings(profile.id, fs)
                                                done()
                                            }
                                        }
                                    )
                                    BillingHubTab.RA_BILLS -> RaBillsScreen(
                                        firms = firms,
                                        employees = employeesList,
                                        attendance = attendanceRecords,
                                        configs = deductionConfigs,
                                        bills = raBills,
                                        onSaveBill = lifecycleViewModel::saveRaBill,
                                        onDeleteBill = lifecycleViewModel::deleteRaBill,
                                        onCreateTaxInvoice = { bill ->
                                            val firm = firms.firstOrNull { it.id == bill.firmId } ?: firms.firstOrNull()
                                            val fs = gstSnapshot.settings.forFirm(firm?.id.orEmpty(), firm?.gstNumber.orEmpty())
                                            val draft = com.example.util.GstBridgeAndAging.buildTaxInvoiceFromRaBill(
                                                bill = bill,
                                                firm = firm,
                                                firmSettings = fs,
                                                parties = gstSnapshot.parties,
                                                todayIso = PayrollFormatters.todayIso()
                                            )
                                            gstViewModel.queueInvoiceDraft(draft)
                                            billingHubTab = BillingHubTab.DOCUMENTS
                                        }
                                    )
                                    BillingHubTab.SITE_PROFIT -> SiteProfitScreen(
                                        firms = firms,
                                        employees = employeesList,
                                        slips = slipsList,
                                        monthlyBillings = monthlyBillings,
                                        siteExpenses = siteExpenses,
                                        initialFirmId = selectedFirmId,
                                        initialSite = selectedSite,
                                        isSaving = isSaving,
                                        onBack = { billingHubTab = BillingHubTab.DOCUMENTS },
                                        onSaveExpense = { exp -> viewModel.saveSiteExpense(exp) },
                                        onDeleteExpense = { id -> viewModel.deleteSiteExpense(id) }
                                    )
                                }
                            }
                        }
                    }

                    composable(Routes.RA_BILLS) {
                        ModuleScaffold(title = "Client RA Bills", onBack = { navController.popBackStack() }) {
                            RaBillsScreen(
                                firms = firms,
                                employees = employeesList,
                                attendance = attendanceRecords,
                                configs = deductionConfigs,
                                bills = raBills,
                                onSaveBill = lifecycleViewModel::saveRaBill,
                                onDeleteBill = lifecycleViewModel::deleteRaBill,
                                onCreateTaxInvoice = { bill ->
                                    val firm = firms.firstOrNull { it.id == bill.firmId } ?: firms.firstOrNull()
                                    val fs = gstSnapshot.settings.forFirm(firm?.id.orEmpty(), firm?.gstNumber.orEmpty())
                                    val draft = com.example.util.GstBridgeAndAging.buildTaxInvoiceFromRaBill(
                                        bill = bill,
                                        firm = firm,
                                        firmSettings = fs,
                                        parties = gstSnapshot.parties,
                                        todayIso = PayrollFormatters.todayIso()
                                    )
                                    gstViewModel.queueInvoiceDraft(draft)
                                    billingHubTab = BillingHubTab.DOCUMENTS
                                    navController.navigate(Routes.GST_BILLING) { launchSingleTop = true }
                                }
                            )
                        }
                    }

                    composable(Routes.CLRA_REGISTERS) {
                        ModuleScaffold(title = "CLRA Audit Registers", onBack = { navController.popBackStack() }) {
                            ClraRegistersScreen(
                                firms = firms,
                                employees = employeesList,
                                attendance = attendanceRecords,
                                advances = advances,
                                configs = deductionConfigs
                            )
                        }
                    }

                    composable(Routes.COMPLIANCE_VAULT) {
                        val expCount = remember(complianceRecords) {
                            complianceRecords.count { it.statusEnum != ComplianceRecordStatus.FILED && it.expiryDate.isNotBlank() }
                        }
                        ModuleScaffold(title = "Compliance Hub", onBack = { navController.popBackStack() }) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                HubTabStrip(
                                    tabs = listOf(
                                        HubTabItem(ComplianceHubTab.CHALLAN.key, ComplianceHubTab.CHALLAN.label),
                                        HubTabItem(ComplianceHubTab.CLRA.key, ComplianceHubTab.CLRA.label),
                                        HubTabItem(ComplianceHubTab.VAULT.key, ComplianceHubTab.VAULT.label, badgeCount = expCount, isAlertBadge = expCount > 0),
                                        HubTabItem(ComplianceHubTab.BONUS.key, ComplianceHubTab.BONUS.label)
                                    ),
                                    selectedId = complianceHubTab.key,
                                    onSelect = { key ->
                                        haptics.tap()
                                        complianceHubTab = ComplianceHubTab.entries.firstOrNull { it.key == key } ?: ComplianceHubTab.CHALLAN
                                    },
                                    testTagPrefix = "compliance_hub_tab"
                                )
                                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                    when (complianceHubTab) {
                                        ComplianceHubTab.CHALLAN -> ChallanSummaryScreen(
                                            firms = firms,
                                            slips = slipsList,
                                            initialFirmId = selectedFirmId,
                                            onBack = { navController.popBackStack() }
                                        )
                                        ComplianceHubTab.CLRA -> ClraRegistersScreen(
                                            firms = firms,
                                            employees = employeesList,
                                            attendance = attendanceRecords,
                                            advances = advances,
                                            configs = deductionConfigs
                                        )
                                        ComplianceHubTab.VAULT -> ComplianceVaultScreen(
                                            firms = firms,
                                            records = complianceRecords,
                                            onSaveRecord = lifecycleViewModel::saveComplianceRecord,
                                            onDeleteRecord = lifecycleViewModel::deleteComplianceRecord
                                        )
                                        ComplianceHubTab.BONUS -> BonusGratuityScreen(
                                            firms = firms,
                                            employees = employeesList,
                                            attendance = attendanceRecords
                                        )
                                    }
                                }
                            }
                        }
                    }

                    composable(Routes.SITE_INCIDENTS) {
                        ModuleScaffold(title = "Site Safety & HSE Register", onBack = { navController.popBackStack() }) {
                            SiteIncidentsScreen(
                                firms = firms,
                                employees = employeesList,
                                incidents = siteIncidents,
                                onSaveIncident = lifecycleViewModel::saveSiteIncident,
                                onDeleteIncident = lifecycleViewModel::deleteSiteIncident
                            )
                        }
                    }

                    composable(
                        route = Routes.HR_LETTERS,
                        arguments = listOf(
                            navArgument("employeeId") { type = NavType.StringType; defaultValue = "" },
                            navArgument("type") { type = NavType.StringType; defaultValue = HrLetterType.OFFER_LETTER.name }
                        )
                    ) { entry ->
                        val preId = entry.arguments?.getString("employeeId").orEmpty()
                        val initType = HrLetterType.fromRaw(entry.arguments?.getString("type"))
                        ModuleScaffold(title = "HR Letters & Gate Passes", onBack = { navController.popBackStack() }) {
                            HrLettersScreen(
                                firms = firms,
                                employees = employeesList,
                                skillLevels = skillLevels,
                                preselectedEmployeeId = preId,
                                initialType = initType,
                                onSaveEmployee = viewModel::saveEmployee,
                                onAddSiteToFirm = viewModel::addSiteToFirm
                            )
                        }
                    }

                    composable(Routes.BONUS_GRATUITY) {
                        ModuleScaffold(title = "Bonus & Gratuity", onBack = { navController.popBackStack() }) {
                            BonusGratuityScreen(
                                firms = firms,
                                employees = employeesList,
                                attendance = attendanceRecords
                            )
                        }
                    }

                    composable(Routes.PC_ACCESS) {
                        ModuleScaffold(title = "PC & Desktop Access", onBack = { navController.popBackStack() }) {
                            PcAccessScreen(
                                config = pcConfig,
                                sessions = pcSessions,
                                activePairingCode = activePairingCode,
                                activePairingExpiresAtMs = activePairingExpiresAtMs,
                                githubRepo = updateConfig.repoInput,
                                ownerEmail = userEmail,
                                onToggleEnabled = { nextEnabled ->
                                    scope.launch {
                                        val res = pcAccessRepo.setEnabled(
                                            userId = currentUserId,
                                            ownerEmail = userEmail,
                                            enabled = nextEnabled,
                                            existingCreatedAt = pcConfig?.createdAt
                                        )
                                        snackbarHostState.showSnackbar(
                                            if (res.isSuccess) {
                                                if (nextEnabled) "PC access enabled" else "PC access paused on all browsers"
                                            } else res.exceptionOrNull()?.message ?: "Could not update PC access"
                                        )
                                    }
                                },
                                onGenerateNewCode = {
                                    val code = PcAccessSecurity.generateSixDigitCode()
                                    val hash = PcAccessSecurity.sha256Hex(code)
                                    val expiresAt = System.currentTimeMillis() + PcAccessSecurity.PAIRING_CODE_TTL_MS
                                    activePairingCode = code
                                    activePairingExpiresAtMs = expiresAt
                                    scope.launch {
                                        val res = pcAccessRepo.publishPairingCode(
                                            userId = currentUserId,
                                            ownerEmail = userEmail,
                                            enabled = pcConfig?.enabled ?: true,
                                            codeHash = hash,
                                            expiresAtMs = expiresAt
                                        )
                                        if (res.isFailure) {
                                            snackbarHostState.showSnackbar(res.exceptionOrNull()?.message ?: "Failed to publish code")
                                        }
                                    }
                                },
                                onApproveSession = { session ->
                                    scope.launch {
                                        val res = pcAccessRepo.updateSessionStatus(currentUserId, session.id, PcSessionStatus.APPROVED, "POPUP")
                                        snackbarHostState.showSnackbar(
                                            if (res.isSuccess) "Approved ${session.deviceLabel.ifBlank { "PC" }}"
                                            else res.exceptionOrNull()?.message ?: "Approval failed"
                                        )
                                    }
                                },
                                onDenySession = { session ->
                                    scope.launch {
                                        pcAccessRepo.updateSessionStatus(currentUserId, session.id, PcSessionStatus.DENIED)
                                        snackbarHostState.showSnackbar("Denied ${session.deviceLabel.ifBlank { "PC" }}")
                                    }
                                },
                                onRevokeSession = { session ->
                                    scope.launch {
                                        pcAccessRepo.updateSessionStatus(currentUserId, session.id, PcSessionStatus.REVOKED)
                                        snackbarHostState.showSnackbar("Revoked ${session.deviceLabel.ifBlank { "PC" }}")
                                    }
                                },
                                onDeleteSession = { session ->
                                    scope.launch { pcAccessRepo.deleteSession(currentUserId, session.id) }
                                },
                                onCopyMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )
                        }
                    }

                    composable(Routes.ALL_IN_ONE_IMPORT) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            HubTabStrip(
                                tabs = listOf(
                                    HubTabItem(ImportHubTab.ALL_IN_ONE.key, ImportHubTab.ALL_IN_ONE.label),
                                    HubTabItem(ImportHubTab.ATTENDANCE.key, ImportHubTab.ATTENDANCE.label),
                                    HubTabItem(ImportHubTab.ECR.key, ImportHubTab.ECR.label)
                                ),
                                selectedId = importHubTab.key,
                                onSelect = { key ->
                                    haptics.tap()
                                    importHubTab = ImportHubTab.entries.firstOrNull { it.key == key } ?: ImportHubTab.ALL_IN_ONE
                                },
                                testTagPrefix = "import_hub_tab"
                            )
                            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                when (importHubTab) {
                                    ImportHubTab.ALL_IN_ONE -> AllInOneImportScreen(
                                        firms = firms,
                                        employees = employeesList,
                                        attendanceRecords = attendanceRecords,
                                        skillLevels = skillLevels,
                                        initialFirmId = defaultFirmIdForCreate,
                                        initialSite = selectedSite,
                                        isSaving = isSaving,
                                        onBack = { navController.popBackStack() },
                                        onCommitRows = { targetFirm, targetSite, targetMonth, rows, onResult ->
                                            viewModel.applyAllInOneImport(
                                                targetFirm = targetFirm,
                                                targetSite = targetSite,
                                                targetMonthYear = targetMonth,
                                                rows = rows,
                                                onResult = onResult
                                            )
                                        }
                                    )
                                    ImportHubTab.ATTENDANCE -> AttendanceUploadScreen(
                                        firms = firms,
                                        employees = employeesList,
                                        attendanceRecords = attendanceRecords,
                                        deductionConfigs = deductionConfigs,
                                        initialFirmId = defaultFirmIdForCreate,
                                        initialSite = selectedSite,
                                        initialMonthYear = currentMonthKey,
                                        initialMode = AttendanceUploadMode.MANDAYS,
                                        isSaving = isSaving,
                                        onBack = { navController.popBackStack() },
                                        onExportTemplate = { firm, monthYear, mode, site ->
                                            viewModel.exportAttendanceTemplate(context, firm, monthYear, mode, site)
                                        },
                                        onImportAttendance = { firm, monthYear, mode, rows, treatAmbiguousAsHours, site, onDone ->
                                            viewModel.importAttendanceUpload(
                                                firm = firm,
                                                monthYear = monthYear,
                                                mode = mode,
                                                rows = rows,
                                                treatAmbiguousOtAsHours = treatAmbiguousAsHours,
                                                siteLocation = site,
                                                onComplete = onDone
                                            )
                                        }
                                    )
                                    ImportHubTab.ECR -> EcrImportScreen(
                                        firms = firms,
                                        initialFirmId = defaultFirmIdForCreate,
                                        existingEmployees = employeesList,
                                        isSaving = isSaving,
                                        onBack = { navController.popBackStack() },
                                        onImport = { firm, siteLocation, entries, mergeDupes, useWages ->
                                            viewModel.importEcrEntries(
                                                targetFirm = firm,
                                                targetSiteLocation = siteLocation,
                                                entries = entries,
                                                updateDuplicates = mergeDupes,
                                                importGrossWagesAsBase = useWages
                                            ) {
                                                viewModel.setSelectedFirm(firm.id)
                                                navController.navigate(Routes.EMPLOYEES) {
                                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                                    launchSingleTop = true
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    composable(Routes.SKILL_LEVELS) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            HubTabStrip(
                                tabs = listOf(
                                    HubTabItem(SkillsRatesHubTab.SKILLS.key, SkillsRatesHubTab.SKILLS.label),
                                    HubTabItem(SkillsRatesHubTab.RATE_SHEET.key, SkillsRatesHubTab.RATE_SHEET.label)
                                ),
                                selectedId = skillsRatesHubTab.key,
                                onSelect = { key ->
                                    haptics.tap()
                                    skillsRatesHubTab = SkillsRatesHubTab.entries.firstOrNull { it.key == key } ?: SkillsRatesHubTab.SKILLS
                                },
                                testTagPrefix = "skills_hub_tab"
                            )
                            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                when (skillsRatesHubTab) {
                                    SkillsRatesHubTab.SKILLS -> SkillLevelsScreen(
                                        skillLevels = skillLevels,
                                        employees = employeesList,
                                        empCompBreakups = empCompBreakups,
                                        customComponents = remember(deductionConfigs, selectedFirmId, firms) {
                                            val fid = selectedFirmId.takeIf { it.isNotBlank() && it != DefaultFirms.ALL_FIRMS_ID }
                                                ?: firms.firstOrNull()?.id ?: DefaultFirms.UTILITY_ID
                                            val docId = com.example.data.model.DeductionConfig.docIdFor(fid, SalarySheetType.COMPLIANCE)
                                            deductionConfigs.firstOrNull { it.id == docId }?.customComponentsList().orEmpty()
                                        },
                                        firms = firms,
                                        initialFirmId = selectedFirmId,
                                        initialSite = selectedSite,
                                        isSaving = isSaving,
                                        onBack = { navController.popBackStack() },
                                        onSaveSkill = { skill, syncAssigned, applyActual, applyCompliance, onDone ->
                                            viewModel.saveSkillLevel(
                                                skill = skill,
                                                syncAssignedWorkers = syncAssigned,
                                                applyActualRates = applyActual,
                                                applyComplianceRates = applyCompliance,
                                                onDone = onDone
                                            )
                                        },
                                        onDeleteSkill = viewModel::deleteSkillLevel,
                                        onSeedDefaults = { firmId, siteLocation ->
                                            viewModel.seedDefaultSkillLevels(firmId, siteLocation)
                                        },
                                        onAssignSkillToEmployees = { empIds, skill, applyActual, applyCompliance, onDone ->
                                            viewModel.assignSkillLevelToEmployees(
                                                employeeIds = empIds,
                                                skill = skill,
                                                applyActualRates = applyActual,
                                                applyComplianceRates = applyCompliance,
                                                updateDesignation = false,
                                                onDone = onDone
                                            )
                                        },
                                        onAddSiteToFirm = { firmId, siteName ->
                                            firms.firstOrNull { it.id == firmId }?.let { firm ->
                                                viewModel.addSiteToFirm(firm, siteName)
                                            }
                                        }
                                    )
                                    SkillsRatesHubTab.RATE_SHEET -> RateSheetScreen(
                                        firms = firms,
                                        initialFirmId = defaultFirmIdForCreate,
                                        initialSite = selectedSite,
                                        initialSheetType = SalarySheetType.ACTUAL,
                                        employees = employeesList,
                                        skillLevels = skillLevels,
                                        isSaving = isSaving,
                                        onBack = { skillsRatesHubTab = SkillsRatesHubTab.SKILLS },
                                        onExportTemplate = { firm, sheetType, site ->
                                            viewModel.exportRateTemplate(context, firm, sheetType, site)
                                        },
                                        onImportRates = { firm, sheetType, rows, site ->
                                            viewModel.importRateSheet(firm, sheetType, rows, site) {}
                                        }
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

    if (showUpdateDialog) {
        AppUpdateDialog(
            state = updateState,
            onDownload = updater::startDownload,
            onInstallOrPermission = { updater.installOrGrantPermission(context) },
            onCancelDownload = updater::cancelDownload,
            onDismiss = updater::dismissDialog
        )
    }

    if (showChangelogDialog) {
        VersionChangelogDialog(
            config = updateConfig,
            state = updateState,
            onCheckNow = { updater.checkForUpdates(manual = true) },
            onOpenUpdateFlow = updater::reopenDialog,
            onOpenSettings = {
                navController.navigate(Routes.SETTINGS) {
                    popUpTo(Routes.DASHBOARD) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            },
            onDismiss = { showChangelogDialog = false }
        )
    }

    if (showQuickJump) {
        val allEmps = (employeesState as? UiState.Success)?.data.orEmpty()
        val allSites = remember(firms, allEmps) {
            (firms.flatMap { it.sitesCsv.split(",") } + allEmps.map { it.siteLocation })
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .sorted()
        }
        QuickJumpPaletteDialog(
            employees = allEmps,
            sites = allSites,
            gstDocs = gstSnapshot.documents,
            gstParties = gstSnapshot.parties,
            gstItems = gstSnapshot.items,
            onNavigate = { targetRoute ->
                navController.navigate(targetRoute) {
                    launchSingleTop = true
                }
            },
            onOpenEmployee = { empId ->
                navController.navigate(Routes.employeeDetail(empId))
            },
            onOpenAddEmployee = {
                pendingHireCandidate = null
                navController.navigate(Routes.EMPLOYEE_ADD)
            },
            onDismiss = { showQuickJump = false }
        )
    }

    if (showAiCopilot) {
        val activeFirmObj = firms.firstOrNull { it.id == selectedFirmId }
        val firmLabel = activeFirmObj?.companyName?.ifBlank { activeFirmObj.shortCode } ?: "All Firms"
        val aiCtx = remember(
            firmLabel, currentMonthKey, dashboardSummary, anomalies, siteHubRows, gstKpis
        ) {
            AiBusinessContext(
                firmScopeLabel = firmLabel,
                monthLabel = PayrollFormatters.monthLabelFromKey(currentMonthKey),
                totalActiveCrew = dashboardSummary.activeEmployees,
                totalInactiveCrew = dashboardSummary.inactiveEmployees,
                kycPendingCount = dashboardSummary.kycPendingCount,
                currentMonthPayrollTotal = dashboardSummary.currentMonthPayrollTotal,
                currentMonthPaidCount = dashboardSummary.currentMonthPaidCount,
                pendingSlipsCount = dashboardSummary.pendingSlipsCount,
                pendingSlipsTotal = dashboardSummary.pendingSlipsTotal,
                alertCount = anomalies.size,
                alertSummaries = anomalies.map { "${it.severity.name}: ${it.title} (${it.subtitle})" },
                siteSummaries = siteHubRows.map {
                    "${it.firmShortCode} ${it.siteLocation}: ${it.activeCrew} crew, est ₹${it.estimatedNetPay.toInt()}, ${it.criticalCount} critical"
                },
                gstBilledFy = gstKpis.totalBilledFy,
                gstCollectedFy = gstKpis.totalCollectedFy,
                gstOutstanding = gstKpis.outstanding,
                gstOverdueCount = gstKpis.overdueCount,
                gstLowStockCount = gstKpis.lowStockCount,
                gstAging0To30 = gstKpis.aging0To30,
                gstAging31To60 = gstKpis.aging31To60,
                gstAging60Plus = gstKpis.aging60Plus
            )
        }
        AiCopilotSheet(
            businessContext = aiCtx,
            firmName = firmLabel,
            briefingState = aiBriefingState,
            scanState = aiScanState,
            draftState = aiDraftState,
            chatMessages = aiChatMessages,
            chatStatus = aiChatStatus,
            onGenerateBriefing = {
                aiCopilotViewModel.generateBriefing(aiCtx) { json ->
                    aiBriefingRepo.saveAiBriefing(currentUserId, json)
                }
            },
            onScanBitmap = aiCopilotViewModel::scanDocumentImage,
            onClearScan = aiCopilotViewModel::clearScan,
            onDraftMessage = { mode, lang, recipient, details ->
                aiCopilotViewModel.draftMessage(mode, lang, recipient, details, firmLabel)
            },
            onSendQuestion = { q -> aiCopilotViewModel.sendAdvisorQuestion(q, aiCtx) },
            onClearChat = aiCopilotViewModel::clearChat,
            onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            onDismiss = { showAiCopilot = false }
        )
    }

    inspectedAnomaly?.let { alert ->
        AffectedWorkersDialog(
            anomaly = alert,
            onDismiss = { inspectedAnomaly = null },
            onOpenWorker = { empId ->
                inspectedAnomaly = null
                navController.navigate(Routes.employeeDetail(empId))
            },
            onOpenActionTool = {
                inspectedAnomaly = null
                dispatchAnomaly(alert)
            }
        )
    }

    nextPopupSession?.let { session ->
        PcAccessRequestDialog(
            session = session,
            onApprove = {
                dismissedPcRequestIds = dismissedPcRequestIds + session.id
                scope.launch {
                    val res = pcAccessRepo.updateSessionStatus(currentUserId, session.id, PcSessionStatus.APPROVED, "POPUP")
                    snackbarHostState.showSnackbar(
                        if (res.isSuccess) "PC Approved: ${session.deviceLabel.ifBlank { "Browser" }}"
                        else res.exceptionOrNull()?.message ?: "Could not approve PC"
                    )
                }
            },
            onDeny = {
                dismissedPcRequestIds = dismissedPcRequestIds + session.id
                scope.launch {
                    pcAccessRepo.updateSessionStatus(currentUserId, session.id, PcSessionStatus.DENIED)
                    snackbarHostState.showSnackbar("PC Request Denied")
                }
            },
            onDismiss = {
                dismissedPcRequestIds = dismissedPcRequestIds + session.id
            }
        )
    }

    if (showOwnerTasks) {
        val dialogCycle = remember(currentMonthKey, reminderConfig) {
            com.example.util.CrewBookRuleEngine.computeBillingCycleWindow(
                currentMonthKey,
                reminderConfig.billingCycleStartDay,
                reminderConfig.billingCycleEndDay
            )
        }
        val smartAlerts = remember(gstSnapshot, employeesList) {
            val today = PayrollFormatters.todayIso()
            val msgs = mutableListOf<String>()
            val overdue = com.example.util.GstBridgeAndAging.overdueDocsWithDays(gstSnapshot.documents, today)
            if (overdue.isNotEmpty()) {
                msgs.add("${overdue.size} overdue invoice(s) totaling ${PayrollFormatters.formatInr(overdue.sumOf { it.balanceDue })}.")
            }
            val lowStock = gstSnapshot.items.count { it.isLowStock }
            if (lowStock > 0) {
                msgs.add("$lowStock Trader item(s) at or below low-stock limit.")
            }
            val gaps = com.example.util.CrewBookRuleEngine.findWorkerComplianceGaps(employeesList)
            if (gaps.isNotEmpty()) {
                msgs.add("${gaps.size} worker compliance/KYC gap(s) (UAN, ESIC, or Bank/IFSC).")
            }
            val dayOfMonth = today.takeLast(2).toIntOrNull() ?: 1
            if (dayOfMonth in 1..3) {
                msgs.add("Reminder: Finalize salary working, send to PF/ESIC consultant & share invoices to CA for GSTR-1.")
            } else if (dayOfMonth in 4..7) {
                msgs.add("Confirm client payments & disburse employee salaries before the 7th.")
            } else if (dayOfMonth in 21..23) {
                msgs.add("Service firm 24th–23rd billing cycle closes on the 23rd.")
            }
            msgs
        }
        com.example.ui.screens.OwnerTasksDialog(
            tasks = ownerTasks,
            config = reminderConfig,
            firms = firms,
            cycleLabel = dialogCycle.label,
            smartAlerts = smartAlerts,
            onSaveTask = { gstViewModel.saveTask(it) },
            onToggleTask = { gstViewModel.toggleTaskDone(it) },
            onDeleteTask = { gstViewModel.deleteTask(it) },
            onSaveConfig = { gstViewModel.saveReminderConfig(it) },
            onDismiss = { showOwnerTasks = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModuleScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    val haptics = rememberCrewBookHaptics()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            haptics.tap()
                            onBack()
                        },
                        modifier = Modifier.testTag("module_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            content()
        }
    }
}
