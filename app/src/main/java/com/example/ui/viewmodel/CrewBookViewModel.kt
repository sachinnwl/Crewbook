package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.CrewBookRepository
import com.example.data.model.AdvanceEntry
import com.example.data.model.AdvanceType
import com.example.data.model.AttendanceEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.Candidate
import com.example.data.model.CandidateStage
import com.example.data.model.ComplianceWageBreakup
import com.example.data.model.DeductionConfig
import com.example.data.model.DefaultFirms
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.EmployeeDoc
import com.example.data.model.EmployeeDocType
import com.example.data.model.EmploymentStatus
import com.example.data.model.JobRequisition
import com.example.data.model.MonthlyBilling
import com.example.data.model.PaymentStatus
import com.example.data.model.PayrollFormatters
import com.example.data.model.PpeIssue
import com.example.data.model.PpeStatus
import com.example.data.model.RequisitionStatus
import com.example.data.model.SalarySheetType
import com.example.data.model.SalarySlip
import com.example.data.model.SiteExpense
import com.example.data.model.SkillLevel
import com.example.data.model.UiState
import com.example.util.AllInOneCommitSummary
import com.example.util.AttendanceImportEngine
import com.example.util.AttendanceUploadMode
import com.example.util.BankExportFormat
import com.example.util.BankPayoutRow
import com.example.util.BankTransferEngine
import com.example.util.ImportPreviewRow
import com.example.util.ParsedAttendanceRow
import com.example.util.ParsedBankRow
import com.example.util.ParsedEcrEntry
import com.example.util.ParsedRateRow
import com.example.ui.components.PayrollTrendPoint
import com.example.util.SalarySheetPdfGenerator
import com.example.util.SalarySheetRow
import com.example.util.SalarySheetTotals
import com.example.util.SalarySlipPdfGenerator
import com.example.util.XlsxEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class EmployeeFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    ON_LEAVE("On Leave"),
    INACTIVE("Inactive"),
    KYC_PENDING("KYC Pending")
}

data class CelebrationAlert(
    val employee: Employee,
    val type: String, // "Birthday" or "Anniversary"
    val daysAway: Int,
    val displayDate: String
)

data class FirmSiteMatrixRow(
    val site: String,
    val utilityCount: Int,
    val vedantCount: Int
)

data class DashboardSummary(
    val totalEmployees: Int = 0,
    val activeEmployees: Int = 0,
    val inactiveEmployees: Int = 0,
    val kycPendingCount: Int = 0,
    val flaggedNotesCount: Int = 0,
    val utilityCount: Int = 0,
    val vedantCount: Int = 0,
    val everestCount: Int = 0,
    val birlanuCount: Int = 0,
    val siteBreakdown: List<Pair<String, Int>> = emptyList(),
    val firmSiteMatrix: List<FirmSiteMatrixRow> = emptyList(),
    val pinnedEmployees: List<Employee> = emptyList(),
    val upcomingCelebrations: List<CelebrationAlert> = emptyList(),
    val activeUanCount: Int = 0,
    val activeEsiCount: Int = 0,
    val activeDobDojCount: Int = 0,
    val activeMobileCount: Int = 0,
    val currentMonthKey: String = PayrollFormatters.currentMonthYear(),
    val currentMonthPayrollTotal: Double = 0.0,
    val currentMonthPaidCount: Int = 0,
    val pendingSlipsCount: Int = 0,
    val pendingSlipsTotal: Double = 0.0,
    val recentSlips: List<SalarySlip> = emptyList(),
    val monthlyPayrollTrend: List<PayrollTrendPoint> = emptyList()
)

sealed interface CrewBookEvent {
    data class ShowMessage(val message: String) : CrewBookEvent
    data class ShowError(val message: String) : CrewBookEvent
    data class PdfReady(
        val file: File,
        val slip: SalarySlip,
        val action: PdfAction
    ) : CrewBookEvent
    data class SheetPdfReady(
        val file: File,
        val subject: String,
        val body: String,
        val preview: Boolean
    ) : CrewBookEvent
    data class XlsxReady(
        val file: File,
        val subject: String,
        val body: String
    ) : CrewBookEvent
    data class FileReady(
        val file: File,
        val mimeType: String,
        val subject: String
    ) : CrewBookEvent
}

enum class PdfAction {
    PREVIEW,
    SHARE,
    WHATSAPP
}

class CrewBookViewModel(
    private val repository: CrewBookRepository,
    val currentUserId: String
) : ViewModel() {

    init {
        viewModelScope.launch {
            repository.ensureDefaultFirmsSeeded(currentUserId)
            val cleaned = repository.cleanupLegacyDuplicateFirms(currentUserId)
            cleaned.onSuccess { count ->
                if (count > 0) {
                    _events.emit(
                        CrewBookEvent.ShowMessage("Cleaned up duplicate firms ($count records merged)")
                    )
                }
            }
            val cleanedSites = repository.cleanDuplicateSitesAndVerifyFirms(currentUserId)
            cleanedSites.onSuccess { count ->
                if (count > 0) {
                    _events.emit(
                        CrewBookEvent.ShowMessage("Standardized $count site name(s) to Title Case")
                    )
                }
            }
        }
    }

    val firmsState: StateFlow<List<BusinessProfile>> =
        repository.observeFirms(currentUserId)
            .catch { error ->
                handleStreamError("firms", error)
                emit(DefaultFirms.list.map { it.copy(userId = currentUserId) })
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = DefaultFirms.list.map { it.copy(userId = currentUserId) }
            )

    val skillLevelsState: StateFlow<List<SkillLevel>> =
        repository.observeSkillLevels(currentUserId)
            .catch { error ->
                handleStreamError("skill_levels", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val empCompBreakupsState: StateFlow<Map<String, ComplianceWageBreakup>> =
        repository.observeEmployeeComplianceBreakups(currentUserId)
            .catch { emit(emptyMap()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyMap()
            )

    fun resolveComplianceBreakup(employee: Employee): ComplianceWageBreakup? {
        empCompBreakupsState.value[employee.id]?.takeIf { it.isConfigured }?.let { return it }
        if (employee.skillLevelId.isNotBlank()) {
            skillLevelsState.value.firstOrNull { it.id == employee.skillLevelId }
                ?.complianceBreakup?.takeIf { it.isConfigured }
                ?.let { return it }
        }
        return null
    }

    fun saveEmployeeComplianceBreakup(employeeId: String, breakup: ComplianceWageBreakup) {
        if (employeeId.isBlank()) return
        viewModelScope.launch {
            repository.saveEmployeeComplianceBreakup(currentUserId, employeeId, breakup)
        }
    }

    val deductionConfigsState: StateFlow<List<DeductionConfig>> =
        repository.observeDeductionConfigs(currentUserId)
            .catch { error ->
                handleStreamError("deduction_configs", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val attendanceState: StateFlow<List<AttendanceEntry>> =
        repository.observeAttendance(currentUserId)
            .catch { error ->
                handleStreamError("attendance", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val monthlyBillingState: StateFlow<List<MonthlyBilling>> =
        repository.observeMonthlyBilling(currentUserId)
            .catch { error ->
                handleStreamError("monthly_billing", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val advancesState: StateFlow<List<AdvanceEntry>> =
        repository.observeAdvances(currentUserId)
            .catch { error ->
                handleStreamError("advances", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val siteExpensesState: StateFlow<List<SiteExpense>> =
        repository.observeSiteExpenses(currentUserId)
            .catch { error ->
                handleStreamError("site_expenses", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val employeeDocsState: StateFlow<List<EmployeeDoc>> =
        repository.observeEmployeeDocs(currentUserId)
            .catch { error ->
                handleStreamError("employee_docs", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val ppeIssuesState: StateFlow<List<PpeIssue>> =
        repository.observePpeIssues(currentUserId)
            .catch { error ->
                handleStreamError("ppe_issues", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val jobRequisitionsState: StateFlow<List<JobRequisition>> =
        repository.observeJobRequisitions(currentUserId)
            .catch { error ->
                handleStreamError("job_requisitions", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val candidatesState: StateFlow<List<Candidate>> =
        repository.observeCandidates(currentUserId)
            .catch { error ->
                handleStreamError("candidates", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    private val _selectedFirmId = MutableStateFlow(DefaultFirms.ALL_FIRMS_ID)
    val selectedFirmId: StateFlow<String> = _selectedFirmId.asStateFlow()

    private val _selectedSite = MutableStateFlow(DefaultSites.ALL_SITES)
    val selectedSite: StateFlow<String> = _selectedSite.asStateFlow()

    val employeesState: StateFlow<UiState<List<Employee>>> =
        repository.observeEmployees(currentUserId)
            .map<List<Employee>, UiState<List<Employee>>> { UiState.Success(it) }
            .catch { error ->
                val root = handleStreamError("employees", error)
                emit(UiState.Error(root?.message ?: "Unable to load employees"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val salarySlipsState: StateFlow<UiState<List<SalarySlip>>> =
        repository.observeSalarySlips(currentUserId)
            .map<List<SalarySlip>, UiState<List<SalarySlip>>> { UiState.Success(it) }
            .catch { error ->
                val root = handleStreamError("salary_slips", error)
                emit(UiState.Error(root?.message ?: "Unable to load salary slips"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val dashboardSummary: StateFlow<DashboardSummary> =
        combine(employeesState, salarySlipsState, selectedFirmId) { empState, slipState, firmFilter ->
            val allEmployees = (empState as? UiState.Success)?.data.orEmpty()
            val allSlips = (slipState as? UiState.Success)?.data.orEmpty()

            val employees = if (firmFilter == DefaultFirms.ALL_FIRMS_ID) {
                allEmployees
            } else {
                allEmployees.filter { it.firmId == firmFilter }
            }
            val slips = if (firmFilter == DefaultFirms.ALL_FIRMS_ID) {
                allSlips
            } else {
                allSlips.filter { it.firmId == firmFilter }
            }

            val currentMonth = PayrollFormatters.currentMonthYear()
            val currentMonthSlips = slips.filter { it.monthYear == currentMonth }
            val activeList = employees.filter { it.statusEnum == EmploymentStatus.ACTIVE }
            val pendingSlips = slips.filter { it.paymentStatusEnum == PaymentStatus.PENDING }
            val siteCounts = activeList
                .groupBy { it.siteLocation.trim().ifBlank { "Unassigned" } }
                .map { (site, list) -> site to list.size }
                .sortedWith(compareBy<Pair<String, Int>> { it.first == "Unassigned" }.thenByDescending { it.second })

            val allActive = allEmployees.filter { it.statusEnum == EmploymentStatus.ACTIVE }
            val matrixSites = allActive
                .map { it.siteLocation.trim().ifBlank { "Unassigned" } }
                .distinctBy { it.lowercase() }
                .sortedWith(compareBy<String> { it == "Unassigned" }.thenBy { it.lowercase() })
            val matrix = matrixSites.map { site ->
                FirmSiteMatrixRow(
                    site = site,
                    utilityCount = allActive.count {
                        it.firmId == DefaultFirms.UTILITY_ID &&
                            it.siteLocation.trim().ifBlank { "Unassigned" }.equals(site, ignoreCase = true)
                    },
                    vedantCount = allActive.count {
                        it.firmId == DefaultFirms.VEDANT_ID &&
                            it.siteLocation.trim().ifBlank { "Unassigned" }.equals(site, ignoreCase = true)
                    }
                )
            }
            val pinned = employees.filter { it.isPinned }.sortedBy { it.fullName.lowercase() }
            val celebrations = computeUpcomingCelebrations(activeList)
            val flaggedCount = activeList.count { emp ->
                val note = emp.notes.lowercase()
                note.contains("verify") || note.contains("typo") || note.contains("mismatch") || note.contains("mhab0000187")
            }

            val currentMonthSlipsActual = currentMonthSlips.filter { it.sheetTypeEnum == SalarySheetType.ACTUAL }
            val heroPayrollTotal = if (currentMonthSlipsActual.isNotEmpty()) {
                currentMonthSlipsActual.sumOf { it.netPay }
            } else {
                currentMonthSlips.sumOf { it.netPay }
            }
            val trendPoints = buildLastSixMonthKeys(currentMonth).map { key ->
                val monthRows = slips.filter { it.monthYear == key }
                val actualRows = monthRows.filter { it.sheetTypeEnum == SalarySheetType.ACTUAL }
                val total = (if (actualRows.isNotEmpty()) actualRows else monthRows).sumOf { it.netPay }
                val shortLbl = PayrollFormatters.monthLabelFromKey(key).take(3)
                PayrollTrendPoint(monthKey = key, shortLabel = shortLbl, totalAmount = total)
            }

            DashboardSummary(
                totalEmployees = employees.size,
                activeEmployees = activeList.size,
                inactiveEmployees = employees.count { it.statusEnum == EmploymentStatus.INACTIVE },
                kycPendingCount = activeList.count { !it.hasCompleteKyc },
                flaggedNotesCount = flaggedCount,
                utilityCount = allEmployees.count { it.firmId == DefaultFirms.UTILITY_ID },
                vedantCount = allEmployees.count { it.firmId == DefaultFirms.VEDANT_ID },
                everestCount = allEmployees.count { it.siteLocation.equals("Everest", ignoreCase = true) },
                birlanuCount = allEmployees.count { it.siteLocation.equals("Birlanu", ignoreCase = true) },
                siteBreakdown = siteCounts,
                firmSiteMatrix = matrix,
                pinnedEmployees = pinned,
                upcomingCelebrations = celebrations,
                activeUanCount = activeList.count { it.uanNumber.isNotBlank() },
                activeEsiCount = activeList.count { it.esiNumber.isNotBlank() },
                activeDobDojCount = activeList.count { it.dateOfBirth.isNotBlank() && it.dateOfJoining.isNotBlank() },
                activeMobileCount = activeList.count { it.mobileNumber.filter { ch -> ch.isDigit() }.length >= 10 },
                currentMonthKey = currentMonth,
                currentMonthPayrollTotal = heroPayrollTotal,
                currentMonthPaidCount = (if (currentMonthSlipsActual.isNotEmpty()) currentMonthSlipsActual else currentMonthSlips)
                    .count { it.paymentStatusEnum == PaymentStatus.PAID },
                pendingSlipsCount = pendingSlips.size,
                pendingSlipsTotal = pendingSlips.sumOf { it.netPay },
                recentSlips = slips.take(5),
                monthlyPayrollTrend = trendPoints
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = DashboardSummary()
        )

    private val _employeeSearch = MutableStateFlow("")
    val employeeSearch: StateFlow<String> = _employeeSearch.asStateFlow()

    private val _employeeFilter = MutableStateFlow(EmployeeFilter.ACTIVE)
    val employeeFilter: StateFlow<EmployeeFilter> = _employeeFilter.asStateFlow()

    private val _slipMonthFilter = MutableStateFlow("ALL")
    val slipMonthFilter: StateFlow<String> = _slipMonthFilter.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _events = MutableSharedFlow<CrewBookEvent>()
    val events: SharedFlow<CrewBookEvent> = _events.asSharedFlow()

    fun setSelectedFirm(firmId: String) {
        _selectedFirmId.value = firmId
        _selectedSite.value = DefaultSites.ALL_SITES
    }

    fun setSelectedSite(site: String) {
        _selectedSite.value = site
    }

    fun setEmployeeSearch(query: String) {
        _employeeSearch.value = query
    }

    fun setEmployeeFilter(filter: EmployeeFilter) {
        _employeeFilter.value = filter
    }

    fun setSlipMonthFilter(monthKey: String) {
        _slipMonthFilter.value = monthKey
    }

    fun resolveFirmForSlip(slip: SalarySlip): BusinessProfile? {
        val firms = firmsState.value
        return firms.firstOrNull { it.id == slip.firmId && slip.firmId.isNotBlank() }
            ?: firms.firstOrNull { it.companyName.equals(slip.firmName, ignoreCase = true) && slip.firmName.isNotBlank() }
            ?: firms.firstOrNull()
    }

    fun deductionConfigFor(firmId: String, sheetType: SalarySheetType): DeductionConfig {
        val id = DeductionConfig.docIdFor(firmId, sheetType)
        return deductionConfigsState.value.firstOrNull { it.id == id }
            ?: DeductionConfig.defaultFor(firmId, sheetType, currentUserId)
    }

    fun currentEmployees(): List<Employee> =
        (employeesState.value as? UiState.Success)?.data.orEmpty()

    fun currentSlips(): List<SalarySlip> =
        (salarySlipsState.value as? UiState.Success)?.data.orEmpty()

    fun addSiteToFirm(firm: BusinessProfile, newSite: String) {
        val canonical = DefaultSites.canonicalSiteName(newSite)
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.addSiteToFirm(currentUserId, firm, canonical)
            _isSaving.value = false
            res.fold(
                onSuccess = { _events.emit(CrewBookEvent.ShowMessage("Added site \"$canonical\" to ${DefaultFirms.shortLabelFor(firm)}")) },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to add site")) }
            )
        }
    }

    fun assignSiteToEmployees(
        employeeIds: List<String>,
        targetSite: String,
        targetFirm: BusinessProfile? = null,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val cleanSite = DefaultSites.canonicalSiteName(targetSite)
            _isSaving.value = true
            val res = repository.assignSiteBatch(
                userId = currentUserId,
                employeeIds = employeeIds,
                targetSite = cleanSite,
                targetFirm = targetFirm
            )
            if (res.isSuccess && cleanSite.isNotEmpty()) {
                val activeFirm = targetFirm ?: firmsState.value.firstOrNull { it.id == _selectedFirmId.value }
                if (activeFirm != null && activeFirm.sitesList.none { it.equals(cleanSite, ignoreCase = true) }) {
                    repository.addSiteToFirm(currentUserId, activeFirm, cleanSite)
                }
            }
            _isSaving.value = false
            res.fold(
                onSuccess = { count ->
                    val label = if (count == 1) "1 employee" else "$count employees"
                    val firmSuffix = targetFirm?.let { " (${DefaultFirms.shortLabelFor(it)})" }.orEmpty()
                    val msg = if (cleanSite.isEmpty()) {
                        if (targetFirm != null) "Moved $label to ${DefaultFirms.shortLabelFor(targetFirm)} (Unassigned)"
                        else "Cleared site for $label"
                    } else {
                        "Moved $label to $cleanSite$firmSuffix"
                    }
                    _events.emit(CrewBookEvent.ShowMessage(msg))
                    onDone()
                },
                onFailure = { error ->
                    _events.emit(CrewBookEvent.ShowError(error.message ?: "Failed to move employees"))
                }
            )
        }
    }

    fun toggleEmployeePinned(employee: Employee) {
        val next = !employee.isPinned
        viewModelScope.launch {
            val res = repository.toggleEmployeePinned(currentUserId, employee.id, next)
            res.fold(
                onSuccess = {
                    val msg = if (next) "Pinned ${employee.fullName} to Home" else "Unpinned ${employee.fullName}"
                    _events.emit(CrewBookEvent.ShowMessage(msg))
                },
                onFailure = { error ->
                    _events.emit(CrewBookEvent.ShowError(error.message ?: "Failed to update pin"))
                }
            )
        }
    }

    fun markSlipsPaidBatch(
        slipIds: List<String>,
        paymentDate: String,
        paymentMode: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.markSlipsPaidBatch(currentUserId, slipIds, paymentDate, paymentMode)
            _isSaving.value = false
            res.fold(
                onSuccess = { count ->
                    _events.emit(CrewBookEvent.ShowMessage("Marked $count ${if (count == 1) "slip" else "slips"} as Paid"))
                    onDone()
                },
                onFailure = { error ->
                    _events.emit(CrewBookEvent.ShowError(error.message ?: "Failed to mark slips paid"))
                }
            )
        }
    }

    fun saveDeductionConfig(config: DeductionConfig, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.saveDeductionConfig(currentUserId, config)
            _isSaving.value = false
            res.fold(
                onSuccess = {
                    _events.emit(CrewBookEvent.ShowMessage("${config.sheetTypeEnum.shortLabel} deduction rules saved"))
                    onDone()
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to save deduction rules")) }
            )
        }
    }

    fun saveAttendanceEntries(entries: List<AttendanceEntry>, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val existingIds = attendanceState.value.map { it.id }.toSet()
            val res = repository.saveAttendanceBatch(currentUserId, entries, existingIds)
            _isSaving.value = false
            res.fold(
                onSuccess = { count ->
                    _events.emit(CrewBookEvent.ShowMessage("Saved attendance for $count employees"))
                    onDone()
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to save attendance")) }
            )
        }
    }

    fun saveMonthlyBilling(billing: MonthlyBilling) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.saveMonthlyBilling(currentUserId, billing)
            _isSaving.value = false
            res.fold(
                onSuccess = { _events.emit(CrewBookEvent.ShowMessage("Billing & margin saved")) },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to save billing")) }
            )
        }
    }

    fun saveEmployee(employee: Employee, onSuccess: (String) -> Unit) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveEmployee(currentUserId, employee)
            _isSaving.value = false
            result.fold(
                onSuccess = { savedId ->
                    _events.emit(
                        CrewBookEvent.ShowMessage(
                            if (employee.id.isBlank()) "Employee added to ${employee.firmName.ifBlank { "crew" }}"
                            else "Employee record updated"
                        )
                    )
                    onSuccess(savedId)
                },
                onFailure = { error ->
                    _events.emit(CrewBookEvent.ShowError(error.message ?: "Failed to save employee"))
                }
            )
        }
    }

    fun importEcrEntries(
        targetFirm: BusinessProfile,
        targetSiteLocation: String,
        entries: List<ParsedEcrEntry>,
        updateDuplicates: Boolean,
        importGrossWagesAsBase: Boolean,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.importEcrEmployees(
                userId = currentUserId,
                targetFirm = targetFirm,
                targetSiteLocation = targetSiteLocation,
                entries = entries,
                existingEmployees = currentEmployees(),
                updateDuplicates = updateDuplicates,
                importGrossWagesAsBase = importGrossWagesAsBase
            )
            _isSaving.value = false
            result.fold(
                onSuccess = { stats ->
                    val summary = buildList {
                        if (stats.createdCount > 0) add("${stats.createdCount} added")
                        if (stats.updatedCount > 0) add("${stats.updatedCount} updated")
                        if (stats.skippedCount > 0) add("${stats.skippedCount} skipped")
                    }.joinToString(", ").ifEmpty { "No changes" }
                    _events.emit(CrewBookEvent.ShowMessage("Import complete: $summary"))
                    onComplete()
                },
                onFailure = { error ->
                    _events.emit(CrewBookEvent.ShowError(error.message ?: "ECR import failed"))
                }
            )
        }
    }

    fun exportRateTemplate(
        context: Context,
        firm: BusinessProfile,
        sheetType: SalarySheetType,
        siteLocation: String = DefaultSites.ALL_SITES
    ) {
        viewModelScope.launch {
            val isSpecificSite = siteLocation.isNotBlank() && siteLocation != DefaultSites.ALL_SITES
            val firmEmployees = currentEmployees().filter { emp ->
                emp.firmId == firm.id &&
                    (!isSpecificSite || emp.siteLocation.trim().equals(siteLocation.trim(), ignoreCase = true))
            }
            if (firmEmployees.isEmpty()) {
                val where = if (isSpecificSite) "${DefaultFirms.shortLabelFor(firm)} • $siteLocation" else DefaultFirms.shortLabelFor(firm)
                _events.emit(CrewBookEvent.ShowError("No employees in $where yet."))
                return@launch
            }
            val result = XlsxEngine.exportRateTemplateXlsx(context, firm, firmEmployees, sheetType, siteLocation)
            result.fold(
                onSuccess = { file ->
                    val scopeLabel = if (isSpecificSite) "${firm.companyName} ($siteLocation)" else firm.companyName
                    _events.emit(
                        CrewBookEvent.XlsxReady(
                            file = file,
                            subject = "$scopeLabel — ${sheetType.label} Rate Sheet",
                            body = "Employee rate sheet (${sheetType.label}) for $scopeLabel. Fill daily wage rates and import back into CrewBook."
                        )
                    )
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to export Excel rate sheet")) }
            )
        }
    }

    fun importRateSheet(
        firm: BusinessProfile,
        sheetType: SalarySheetType,
        rows: List<ParsedRateRow>,
        siteLocation: String = DefaultSites.ALL_SITES,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.importRateSheet(
                userId = currentUserId,
                targetFirmId = firm.id,
                sheetType = sheetType,
                rows = rows,
                existingEmployees = currentEmployees(),
                targetSite = siteLocation,
                skillLevels = skillLevelsState.value
            )
            _isSaving.value = false
            res.fold(
                onSuccess = { stats ->
                    val msg = buildList {
                        add("${stats.updatedCount} updated (${sheetType.shortLabel})")
                        if (stats.unmatchedCount > 0) add("${stats.unmatchedCount} unmatched")
                    }.joinToString(", ")
                    _events.emit(CrewBookEvent.ShowMessage("Rate import complete: $msg"))
                    onComplete()
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Rate import failed")) }
            )
        }
    }

    fun exportSalarySheetXlsx(
        context: Context,
        firm: BusinessProfile,
        siteLabel: String,
        monthYear: String,
        sheetType: SalarySheetType,
        rows: List<SalarySheetRow>,
        totals: SalarySheetTotals,
        serviceChargePercent: Double = 0.0,
        clientBillAmount: Double = 0.0
    ) {
        viewModelScope.launch {
            if (rows.isEmpty()) {
                _events.emit(CrewBookEvent.ShowError("No employees to export for this site."))
                return@launch
            }
            val period = PayrollFormatters.monthLabelFromKey(monthYear)
            val res = XlsxEngine.exportSalarySheetXlsx(
                context, firm, siteLabel, monthYear, sheetType, rows, totals,
                serviceChargePercent = serviceChargePercent,
                clientBillAmount = clientBillAmount
            )
            res.fold(
                onSuccess = { file ->
                    _events.emit(
                        CrewBookEvent.XlsxReady(
                            file = file,
                            subject = "${firm.companyName} — ${sheetType.label} ($siteLabel, $period)",
                            body = "Attached is the ${sheetType.label} Excel sheet for ${firm.companyName} • Site: $siteLabel • $period. Net Payable: ${PayrollFormatters.formatInr(totals.totalNetPay)}."
                        )
                    )
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to export salary sheet Excel")) }
            )
        }
    }

    fun exportSalarySheetPdf(
        context: Context,
        firm: BusinessProfile,
        siteLabel: String,
        monthYear: String,
        sheetType: SalarySheetType,
        rows: List<SalarySheetRow>,
        totals: SalarySheetTotals,
        preview: Boolean,
        serviceChargePercent: Double = 0.0,
        clientBillAmount: Double = 0.0
    ) {
        viewModelScope.launch {
            if (rows.isEmpty()) {
                _events.emit(CrewBookEvent.ShowError("No employees to export for this site."))
                return@launch
            }
            val period = PayrollFormatters.monthLabelFromKey(monthYear)
            val res = SalarySheetPdfGenerator.generatePdf(
                context, firm, siteLabel, monthYear, sheetType, rows, totals,
                serviceChargePercent = serviceChargePercent,
                clientBillAmount = clientBillAmount
            )
            res.fold(
                onSuccess = { file ->
                    _events.emit(
                        CrewBookEvent.SheetPdfReady(
                            file = file,
                            subject = "${firm.companyName} — ${sheetType.label} ($siteLabel, $period)",
                            body = "Attached is the printable ${sheetType.label} PDF for ${firm.companyName} • Site: $siteLabel • $period. Net Payable: ${PayrollFormatters.formatInr(totals.totalNetPay)}.",
                            preview = preview
                        )
                    )
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to generate salary sheet PDF")) }
            )
        }
    }

    fun generateSlipsFromSheet(
        monthYear: String,
        rows: List<SalarySheetRow>,
        attendanceToSave: List<AttendanceEntry>,
        onComplete: () -> Unit = {}
    ) {
        val activeRows = rows.filter { it.presentDays > 0.0 || it.otDays > 0.0 || it.otHours > 0.0 || it.pieceUnits > 0.0 }
        if (activeRows.isEmpty()) {
            viewModelScope.launch {
                _events.emit(CrewBookEvent.ShowError("Enter Present Days, Piece Units, or OT for at least one employee first."))
            }
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            val existingAttIds = attendanceState.value.map { it.id }.toSet()
            repository.saveAttendanceBatch(currentUserId, attendanceToSave, existingAttIds)
            val slips = activeRows.map { it.toSalarySlip(monthYear) }
            val res = repository.saveSalarySlipsBatch(currentUserId, slips, currentSlips())
            _isSaving.value = false
            res.fold(
                onSuccess = { count ->
                    val typeLabel = activeRows.first().sheetType.shortLabel
                    _events.emit(CrewBookEvent.ShowMessage("Generated $count $typeLabel salary slips for ${PayrollFormatters.monthLabelFromKey(monthYear)}"))
                    onComplete()
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to generate salary slips")) }
            )
        }
    }

    fun deleteEmployee(employeeId: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deleteEmployee(currentUserId, employeeId)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _events.emit(CrewBookEvent.ShowMessage("Employee removed"))
                    onSuccess()
                },
                onFailure = { error ->
                    _events.emit(CrewBookEvent.ShowError(error.message ?: "Failed to delete employee"))
                }
            )
        }
    }

    fun saveSalarySlip(
        context: Context,
        slip: SalarySlip,
        exportAction: PdfAction? = null,
        onSaved: (SalarySlip) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveSalarySlip(currentUserId, slip)
            result.fold(
                onSuccess = { savedSlip ->
                    // Auto-log advance recovery cleanly without double-counting on re-save
                    if (savedSlip.advanceDeduction > 0.0) {
                        val recId = "rec_${savedSlip.id}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
                        val existingRec = advancesState.value.firstOrNull { it.id == recId }
                        val recEntry = AdvanceEntry(
                            id = if (existingRec != null) recId else "",
                            employeeId = savedSlip.employeeId,
                            employeeName = savedSlip.employeeName,
                            firmId = savedSlip.firmId,
                            siteLocation = savedSlip.siteLocation,
                            monthYear = savedSlip.monthYear,
                            entryDate = savedSlip.paymentDate.ifBlank { PayrollFormatters.todayIso() },
                            type = AdvanceType.RECOVERY.name,
                            amount = savedSlip.advanceDeduction,
                            paymentMode = "Salary Deduction",
                            sourceSlipId = savedSlip.id,
                            note = "Recovered via ${savedSlip.periodLabel} slip"
                        )
                        if (existingRec == null && advancesState.value.none { it.sourceSlipId == savedSlip.id && it.typeEnum == AdvanceType.RECOVERY }) {
                            repository.saveAdvanceEntry(currentUserId, recEntry)
                        } else if (existingRec != null) {
                            repository.saveAdvanceEntry(currentUserId, recEntry)
                        }
                    }
                    _isSaving.value = false
                    _events.emit(CrewBookEvent.ShowMessage("Salary slip saved for ${savedSlip.employeeName}"))
                    onSaved(savedSlip)
                    if (exportAction != null) {
                        exportSlipPdf(context, savedSlip, exportAction)
                    }
                },
                onFailure = { error ->
                    _isSaving.value = false
                    _events.emit(CrewBookEvent.ShowError(error.message ?: "Failed to save salary slip"))
                }
            )
        }
    }

    fun exportSlipPdf(context: Context, slip: SalarySlip, action: PdfAction) {
        viewModelScope.launch {
            val profile = resolveFirmForSlip(slip)
            val fallbackBreakup = if (slip.sheetTypeEnum == SalarySheetType.COMPLIANCE) {
                val emp = (employeesState.value as? UiState.Success)?.data
                    ?.firstOrNull { it.id == slip.employeeId }
                emp?.let { resolveComplianceBreakup(it) }
            } else null
            val result = SalarySlipPdfGenerator.generatePdf(context, slip, profile, fallbackBreakup)
            result.fold(
                onSuccess = { file ->
                    _events.emit(CrewBookEvent.PdfReady(file, slip, action))
                },
                onFailure = { error ->
                    _events.emit(CrewBookEvent.ShowError(error.message ?: "Failed to generate PDF"))
                }
            )
        }
    }

    fun toggleSlipStatus(slip: SalarySlip) {
        val next = if (slip.paymentStatusEnum == PaymentStatus.PAID) PaymentStatus.PENDING else PaymentStatus.PAID
        viewModelScope.launch {
            val result = repository.updateSalarySlipStatus(currentUserId, slip.id, next)
            result.fold(
                onSuccess = {
                    _events.emit(CrewBookEvent.ShowMessage("Marked as ${next.label}"))
                },
                onFailure = { error ->
                    _events.emit(CrewBookEvent.ShowError(error.message ?: "Failed to update payment status"))
                }
            )
        }
    }

    fun deleteSalarySlip(slipId: String) {
        viewModelScope.launch {
            val result = repository.deleteSalarySlip(currentUserId, slipId)
            result.fold(
                onSuccess = { _events.emit(CrewBookEvent.ShowMessage("Salary slip deleted")) },
                onFailure = { error ->
                    _events.emit(CrewBookEvent.ShowError(error.message ?: "Failed to delete salary slip"))
                }
            )
        }
    }

    fun saveBusinessProfile(firmId: String, profile: BusinessProfile, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveBusinessProfile(currentUserId, firmId, profile)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _events.emit(CrewBookEvent.ShowMessage("${profile.companyName} details saved"))
                    onSaved()
                },
                onFailure = { error ->
                    _events.emit(CrewBookEvent.ShowError(error.message ?: "Failed to save firm details"))
                }
            )
        }
    }

    fun deleteBusinessProfile(firmId: String, companyName: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deleteBusinessProfile(currentUserId, firmId)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _events.emit(CrewBookEvent.ShowMessage("$companyName removed"))
                    onDeleted()
                },
                onFailure = { error ->
                    _events.emit(CrewBookEvent.ShowError(error.message ?: "Failed to delete firm"))
                }
            )
        }
    }

    fun cleanSiteTyposAndVerifyFirms(manual: Boolean = true) {
        viewModelScope.launch {
            if (manual) _isSaving.value = true
            val firmClean = repository.cleanupLegacyDuplicateFirms(currentUserId).getOrDefault(0)
            val siteRes = repository.cleanDuplicateSitesAndVerifyFirms(currentUserId)
            if (manual) _isSaving.value = false
            siteRes.fold(
                onSuccess = { siteClean ->
                    val total = firmClean + siteClean
                    if (manual || total > 0) {
                        val msg = if (total > 0) {
                            "Cleaned $total site typo(s) & verified firms!"
                        } else {
                            "All sites & firms are already clean and verified."
                        }
                        _events.emit(CrewBookEvent.ShowMessage(msg))
                    }
                },
                onFailure = { error ->
                    if (manual) {
                        _events.emit(CrewBookEvent.ShowError(error.message ?: "Site cleanup failed"))
                    }
                }
            )
        }
    }

    // ---- Advances ----

    fun saveAdvanceEntry(entry: AdvanceEntry, onSaved: (AdvanceEntry) -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveAdvanceEntry(currentUserId, entry)
            _isSaving.value = false
            result.fold(
                onSuccess = { saved ->
                    val label = if (saved.typeEnum == AdvanceType.RECOVERY) "Recovery logged" else "Advance logged"
                    _events.emit(CrewBookEvent.ShowMessage("$label for ${saved.employeeName}"))
                    onSaved(saved)
                },
                onFailure = {
                    _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to save advance"))
                }
            )
        }
    }

    fun deleteAdvanceEntry(advanceId: String) {
        viewModelScope.launch {
            val res = repository.deleteAdvanceEntry(currentUserId, advanceId)
            res.fold(
                onSuccess = { _events.emit(CrewBookEvent.ShowMessage("Advance entry deleted")) },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to delete entry")) }
            )
        }
    }

    // ---- Site Expenses ----

    fun saveSiteExpense(expense: SiteExpense, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.saveSiteExpense(currentUserId, expense)
            _isSaving.value = false
            res.fold(
                onSuccess = {
                    _events.emit(CrewBookEvent.ShowMessage("Site expense saved"))
                    onSaved()
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to save expense")) }
            )
        }
    }

    fun deleteSiteExpense(expenseId: String) {
        viewModelScope.launch {
            val res = repository.deleteSiteExpense(currentUserId, expenseId)
            res.fold(
                onSuccess = { _events.emit(CrewBookEvent.ShowMessage("Expense deleted")) },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to delete expense")) }
            )
        }
    }

    // ---- Worker Document Vault ----

    fun saveEmployeeDoc(employeeId: String, docType: EmployeeDocType, imageBase64: String, note: String = "") {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.saveEmployeeDoc(currentUserId, employeeId, docType, imageBase64, note)
            _isSaving.value = false
            res.fold(
                onSuccess = { _events.emit(CrewBookEvent.ShowMessage("${docType.label} saved")) },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to save document")) }
            )
        }
    }

    fun deleteEmployeeDoc(employeeId: String, docType: EmployeeDocType) {
        viewModelScope.launch {
            val res = repository.deleteEmployeeDoc(currentUserId, employeeId, docType)
            res.fold(
                onSuccess = { _events.emit(CrewBookEvent.ShowMessage("${docType.label} removed")) },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to remove document")) }
            )
        }
    }

    // ---- PPE & Uniform Issue Log ----

    fun savePpeIssue(issue: PpeIssue, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.savePpeIssue(currentUserId, issue)
            _isSaving.value = false
            res.fold(
                onSuccess = { saved ->
                    val statusLabel = PpeStatus.fromRaw(saved.status).label
                    _events.emit(CrewBookEvent.ShowMessage("${saved.category} marked $statusLabel"))
                    onSaved()
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to save PPE entry")) }
            )
        }
    }

    fun deletePpeIssue(issueId: String) {
        viewModelScope.launch {
            val res = repository.deletePpeIssue(currentUserId, issueId)
            res.fold(
                onSuccess = { _events.emit(CrewBookEvent.ShowMessage("PPE record deleted")) },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to delete PPE record")) }
            )
        }
    }

    // ---- Client Hiring Board ----

    fun saveJobRequisition(req: JobRequisition, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.saveJobRequisition(currentUserId, req)
            _isSaving.value = false
            res.fold(
                onSuccess = { saved ->
                    _events.emit(CrewBookEvent.ShowMessage("Need saved: ${saved.roleTrade}"))
                    onSaved()
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to save requirement")) }
            )
        }
    }

    fun deleteJobRequisition(reqId: String) {
        viewModelScope.launch {
            val res = repository.deleteJobRequisition(currentUserId, reqId)
            res.fold(
                onSuccess = { _events.emit(CrewBookEvent.ShowMessage("Requirement deleted")) },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to delete requirement")) }
            )
        }
    }

    fun saveCandidate(candidate: Candidate, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.saveCandidate(currentUserId, candidate)
            _isSaving.value = false
            res.fold(
                onSuccess = { saved ->
                    _events.emit(CrewBookEvent.ShowMessage("${saved.fullName} (${saved.stageEnum.label}) saved"))
                    onSaved()
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to save candidate")) }
            )
        }
    }

    fun deleteCandidate(candidateId: String) {
        viewModelScope.launch {
            val res = repository.deleteCandidate(currentUserId, candidateId)
            res.fold(
                onSuccess = { _events.emit(CrewBookEvent.ShowMessage("Candidate removed")) },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to remove candidate")) }
            )
        }
    }

    fun markCandidateHired(candidate: Candidate, employeeId: String) {
        viewModelScope.launch {
            repository.saveCandidate(
                currentUserId,
                candidate.copy(stage = CandidateStage.HIRED.name, hiredEmployeeId = employeeId)
            )
            if (candidate.requisitionId.isNotBlank()) {
                val req = jobRequisitionsState.value.firstOrNull { it.id == candidate.requisitionId }
                if (req != null) {
                    val newFilled = (req.headcountFilled + 1).coerceAtMost(5000)
                    val newStatus = if (newFilled >= req.headcountNeeded) RequisitionStatus.FILLED.name else req.status
                    repository.saveJobRequisition(
                        currentUserId,
                        req.copy(headcountFilled = newFilled, status = newStatus)
                    )
                }
            }
        }
    }

    // ---- Bank NEFT Payout & Excel Import ----

    fun exportBankTemplate(context: Context, firmLabel: String, employees: List<Employee>) {
        viewModelScope.launch {
            if (employees.isEmpty()) {
                _events.emit(CrewBookEvent.ShowError("No employees found to include in bank template."))
                return@launch
            }
            val res = BankTransferEngine.exportBankTemplateXlsx(context, firmLabel, employees)
            res.fold(
                onSuccess = { file ->
                    _events.emit(
                        CrewBookEvent.FileReady(
                            file = file,
                            mimeType = XlsxEngine.MIME_XLSX,
                            subject = "$firmLabel — Bank Details Import Template"
                        )
                    )
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to export bank template")) }
            )
        }
    }

    fun exportBankPayout(
        context: Context,
        firm: BusinessProfile,
        monthYear: String,
        sheetType: SalarySheetType,
        format: BankExportFormat,
        rows: List<BankPayoutRow>
    ) {
        viewModelScope.launch {
            if (rows.isEmpty()) {
                _events.emit(CrewBookEvent.ShowError("Select at least one ready employee to export."))
                return@launch
            }
            val res = BankTransferEngine.exportPayoutFile(context, firm, monthYear, sheetType, format, rows)
            res.fold(
                onSuccess = { file ->
                    _events.emit(
                        CrewBookEvent.FileReady(
                            file = file,
                            mimeType = format.mimeType,
                            subject = "${firm.companyName} — ${format.label} (${PayrollFormatters.monthLabelFromKey(monthYear)})"
                        )
                    )
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to export bank payout file")) }
            )
        }
    }

    fun importBankDetails(
        targetFirmId: String,
        rows: List<ParsedBankRow>,
        onlyFillBlanks: Boolean,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.importBankDetailsBatch(
                userId = currentUserId,
                targetFirmId = targetFirmId,
                rows = rows,
                existingEmployees = currentEmployees(),
                onlyFillBlanks = onlyFillBlanks
            )
            _isSaving.value = false
            res.fold(
                onSuccess = { stats ->
                    if (stats.updatedCount == 0 && stats.unmatchedCount > 0 && stats.skippedNoChangeCount == 0) {
                        _events.emit(
                            CrewBookEvent.ShowError(
                                "0 rows matched this firm (${stats.unmatchedCount} unmatched). Try selecting All Firms or check Employee Names/Codes."
                            )
                        )
                    } else {
                        val parts = buildList {
                            add("${stats.updatedCount} updated")
                            if (stats.skippedNoChangeCount > 0) add("${stats.skippedNoChangeCount} unchanged")
                            if (stats.unmatchedCount > 0) add("${stats.unmatchedCount} unmatched")
                        }.joinToString(", ")
                        _events.emit(CrewBookEvent.ShowMessage("Bank sync: $parts"))
                        if (stats.updatedCount > 0) onComplete()
                    }
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Bank details import failed")) }
            )
        }
    }

    // ---- Mandays & OT Days Upload (per firm & month) ----

    fun exportAttendanceTemplate(
        context: Context,
        firm: BusinessProfile,
        monthYear: String,
        mode: AttendanceUploadMode,
        siteLocation: String = DefaultSites.ALL_SITES
    ) {
        viewModelScope.launch {
            val isSpecificSite = siteLocation.isNotBlank() && siteLocation != DefaultSites.ALL_SITES
            val firmEmployees = currentEmployees().filter { emp ->
                emp.firmId == firm.id &&
                    emp.statusEnum != EmploymentStatus.INACTIVE &&
                    (!isSpecificSite || emp.siteLocation.trim().equals(siteLocation.trim(), ignoreCase = true))
            }
            if (firmEmployees.isEmpty()) {
                val where = if (isSpecificSite) "${DefaultFirms.shortLabelFor(firm)} • $siteLocation" else DefaultFirms.shortLabelFor(firm)
                _events.emit(CrewBookEvent.ShowError("No active employees in $where yet."))
                return@launch
            }
            val res = AttendanceImportEngine.exportTemplateXlsx(
                context = context,
                firm = firm,
                monthYear = monthYear,
                mode = mode,
                employees = firmEmployees,
                existingAttendance = attendanceState.value,
                siteLocation = siteLocation
            )
            res.fold(
                onSuccess = { file ->
                    val monthLabel = PayrollFormatters.monthLabelFromKey(monthYear)
                    val scopeLabel = if (isSpecificSite) "${firm.companyName} ($siteLocation)" else firm.companyName
                    _events.emit(
                        CrewBookEvent.FileReady(
                            file = file,
                            mimeType = XlsxEngine.MIME_XLSX,
                            subject = "$scopeLabel — ${mode.label} ($monthLabel)"
                        )
                    )
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "Failed to export ${mode.shortLabel} template")) }
            )
        }
    }

    fun importAttendanceUpload(
        firm: BusinessProfile,
        monthYear: String,
        mode: AttendanceUploadMode,
        rows: List<ParsedAttendanceRow>,
        treatAmbiguousOtAsHours: Boolean = false,
        siteLocation: String = DefaultSites.ALL_SITES,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val isSpecificSite = siteLocation.isNotBlank() && siteLocation != DefaultSites.ALL_SITES
            val config = deductionConfigFor(firm.id, SalarySheetType.ACTUAL)
            val res = repository.importAttendanceColumnBatch(
                userId = currentUserId,
                targetFirm = firm,
                monthYear = monthYear,
                mode = mode,
                rows = rows,
                existingEmployees = currentEmployees(),
                existingAttendance = attendanceState.value,
                hoursPerDay = config.hoursPerDay.takeIf { it > 0.0 } ?: 8.0,
                treatAmbiguousOtAsHours = treatAmbiguousOtAsHours,
                targetSite = siteLocation
            )
            _isSaving.value = false
            res.fold(
                onSuccess = { stats ->
                    val totalSaved = stats.createdCount + stats.updatedCount
                    val monthLabel = PayrollFormatters.monthLabelFromKey(monthYear)
                    val scopeLabel = if (isSpecificSite) {
                        "${DefaultFirms.shortLabelFor(firm)} • $siteLocation"
                    } else DefaultFirms.shortLabelFor(firm)
                    if (totalSaved == 0 && stats.unmatchedCount > 0 && stats.skippedNoChangeCount == 0) {
                        _events.emit(
                            CrewBookEvent.ShowError(
                                "0 rows matched $scopeLabel. Switch the firm or site chip in Step 1 and try again."
                            )
                        )
                    } else {
                        val parts = buildList {
                            if (stats.updatedCount > 0) add("${stats.updatedCount} updated")
                            if (stats.createdCount > 0) add("${stats.createdCount} added")
                            if (stats.skippedNoChangeCount > 0) add("${stats.skippedNoChangeCount} unchanged")
                            if (stats.unmatchedCount > 0) add("${stats.unmatchedCount} unmatched")
                        }.joinToString(", ").ifEmpty { "No changes" }
                        _events.emit(
                            CrewBookEvent.ShowMessage(
                                "${mode.shortLabel} ($monthLabel • $scopeLabel): $parts"
                            )
                        )
                        if (totalSaved > 0) onComplete()
                    }
                },
                onFailure = { _events.emit(CrewBookEvent.ShowError(it.message ?: "${mode.shortLabel} import failed")) }
            )
        }
    }

    fun applyOcrFieldsToEmployee(
        employeeId: String,
        fields: Map<String, String>,
        onDone: () -> Unit = {}
    ) {
        if (fields.isEmpty()) return
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.updateEmployeeFields(currentUserId, employeeId, fields)
            _isSaving.value = false
            res.fold(
                onSuccess = {
                    _events.emit(
                        CrewBookEvent.ShowMessage("Updated ${fields.size} scanned field${if (fields.size == 1) "" else "s"} from OCR")
                    )
                    onDone()
                },
                onFailure = {
                    _events.emit(CrewBookEvent.ShowError(it.message ?: "Could not save scanned details"))
                }
            )
        }
    }

    fun applyAllInOneImport(
        targetFirm: BusinessProfile,
        targetSite: String,
        targetMonthYear: String,
        rows: List<ImportPreviewRow>,
        onResult: (Result<AllInOneCommitSummary>) -> Unit
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.applyAllInOneImport(
                userId = currentUserId,
                targetFirm = targetFirm,
                targetSite = targetSite,
                targetMonthYear = targetMonthYear,
                rows = rows
            )
            _isSaving.value = false
            res.onSuccess { summary ->
                val total = summary.createdEmployees + summary.updatedEmployees +
                    summary.updatedAttendance + summary.addedAdvances
                _events.emit(CrewBookEvent.ShowMessage("All-in-One Import synced $total record(s)"))
            }.onFailure { err ->
                _events.emit(CrewBookEvent.ShowError(err.message ?: "All-in-One Import failed"))
            }
            onResult(res)
        }
    }

    fun saveSkillLevel(
        skill: SkillLevel,
        syncAssignedWorkers: Boolean = true,
        applyActualRates: Boolean = true,
        applyComplianceRates: Boolean = true,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val isEdit = skill.id.isNotBlank()
            val res = repository.saveSkillLevel(currentUserId, skill)
            res.fold(
                onSuccess = { savedId ->
                    val resolved = skill.copy(id = savedId)
                    var syncedCount = 0
                    val shouldSync = isEdit || syncAssignedWorkers
                    if (shouldSync && (applyActualRates || applyComplianceRates)) {
                        val assignedIds = currentEmployees()
                            .filter { emp ->
                                emp.skillLevelId == savedId &&
                                    (!resolved.isFirmSpecific || emp.firmId == resolved.firmId) &&
                                    (!resolved.isSiteSpecific || DefaultSites.canonicalSiteName(emp.siteLocation).equals(DefaultSites.canonicalSiteName(resolved.siteLocation), ignoreCase = true))
                            }
                            .map { it.id }
                        if (assignedIds.isNotEmpty()) {
                            repository.assignSkillLevelBatch(
                                userId = currentUserId,
                                employeeIds = assignedIds,
                                skill = resolved,
                                applyActualRates = applyActualRates,
                                applyComplianceRates = applyComplianceRates
                            ).onSuccess { syncedCount = it }
                        }
                    }
                    _isSaving.value = false
                    val suffix = if (syncedCount > 0) " • Overwrote rates for $syncedCount worker(s)" else ""
                    _events.emit(CrewBookEvent.ShowMessage("Saved skill \"${skill.name}\"$suffix"))
                    onDone()
                },
                onFailure = { err ->
                    _isSaving.value = false
                    _events.emit(CrewBookEvent.ShowError(err.message ?: "Failed to save skill level"))
                }
            )
        }
    }

    fun deleteSkillLevel(skill: SkillLevel) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.deleteSkillLevel(currentUserId, skill.id)
            _isSaving.value = false
            res.fold(
                onSuccess = { _events.emit(CrewBookEvent.ShowMessage("Deleted skill \"${skill.name}\"")) },
                onFailure = { err -> _events.emit(CrewBookEvent.ShowError(err.message ?: "Delete failed")) }
            )
        }
    }

    fun seedDefaultSkillLevels(firmId: String = "", siteLocation: String = "") {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.seedDefaultSkillLevels(currentUserId, firmId, siteLocation)
            _isSaving.value = false
            res.fold(
                onSuccess = { count ->
                    val scopeNote = when {
                        firmId.isNotBlank() && siteLocation.isNotBlank() && !siteLocation.equals(DefaultSites.ALL_SITES, true) -> " for $siteLocation"
                        firmId.isNotBlank() && firmId != DefaultFirms.ALL_FIRMS_ID -> " for selected firm"
                        else -> ""
                    }
                    val msg = if (count > 0) "Added $count starter skill tiers$scopeNote" else "Starter skill tiers already added$scopeNote"
                    _events.emit(CrewBookEvent.ShowMessage(msg))
                },
                onFailure = { err -> _events.emit(CrewBookEvent.ShowError(err.message ?: "Could not load presets")) }
            )
        }
    }

    fun assignSkillLevelToEmployees(
        employeeIds: List<String>,
        skill: SkillLevel,
        applyActualRates: Boolean = true,
        applyComplianceRates: Boolean = true,
        updateDesignation: Boolean = false,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.assignSkillLevelBatch(
                userId = currentUserId,
                employeeIds = employeeIds,
                skill = skill,
                applyActualRates = applyActualRates,
                applyComplianceRates = applyComplianceRates,
                updateDesignation = updateDesignation
            )
            _isSaving.value = false
            res.fold(
                onSuccess = { count ->
                    val rateNote = buildList {
                        if (updateDesignation) add("Designation")
                        if (applyActualRates && (skill.actualDailyRate > 0 || skill.actualOtHourlyRate > 0)) add("Actual")
                        if (applyComplianceRates && (skill.complianceDailyRate > 0 || skill.complianceOtHourlyRate > 0)) add("Compliance")
                    }.joinToString(" & ")
                    val suffix = if (rateNote.isNotEmpty()) " ($rateNote synced)" else ""
                    _events.emit(CrewBookEvent.ShowMessage("Assigned \"${skill.name}\" to $count worker(s)$suffix"))
                    onDone()
                },
                onFailure = { err ->
                    _events.emit(CrewBookEvent.ShowError(err.message ?: "Skill assignment failed"))
                }
            )
        }
    }

    fun syncSkillRateDrifts(drifts: List<com.example.util.SkillDriftItem>) {
        if (drifts.isEmpty()) return
        viewModelScope.launch {
            _isSaving.value = true
            val grouped = drifts.groupBy { it.skill.id }
            var totalUpdated = 0
            var firstError: String? = null
            for ((_, items) in grouped) {
                val skill = items.first().skill
                val res = repository.assignSkillLevelBatch(
                    userId = currentUserId,
                    employeeIds = items.map { it.employee.id },
                    skill = skill,
                    applyActualRates = skill.actualDailyRate > 0.0,
                    applyComplianceRates = skill.complianceDailyRate > 0.0,
                    updateDesignation = false
                )
                res.onSuccess { totalUpdated += it }
                    .onFailure { if (firstError == null) firstError = it.message }
            }
            _isSaving.value = false
            if (firstError != null && totalUpdated == 0) {
                _events.emit(CrewBookEvent.ShowError(firstError ?: "Skill rate sync failed"))
            } else {
                _events.emit(CrewBookEvent.ShowMessage("Synced rates for $totalUpdated worker(s) from Skill Levels!"))
            }
        }
    }

    private fun handleStreamError(label: String, error: Throwable): Throwable? {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $label", rootError)
        return rootError
    }

    private companion object {
        const val TAG = "CrewBookVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

private fun computeUpcomingCelebrations(activeList: List<Employee>): List<CelebrationAlert> {
    val today = java.util.Calendar.getInstance()
    today.set(java.util.Calendar.HOUR_OF_DAY, 0)
    today.set(java.util.Calendar.MINUTE, 0)
    today.set(java.util.Calendar.SECOND, 0)
    today.set(java.util.Calendar.MILLISECOND, 0)

    val monthNames = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val alerts = mutableListOf<CelebrationAlert>()

    fun checkDate(raw: String, emp: Employee, type: String) {
        val parts = raw.trim().split("-", "/")
        if (parts.size != 3) return
        val day: Int
        val month: Int
        if (parts[0].length == 4) {
            month = parts[1].toIntOrNull() ?: return
            day = parts[2].toIntOrNull() ?: return
        } else {
            day = parts[0].toIntOrNull() ?: return
            month = parts[1].toIntOrNull() ?: return
        }
        if (month !in 1..12 || day !in 1..31) return

        val next = java.util.Calendar.getInstance().apply {
            clear()
            set(today.get(java.util.Calendar.YEAR), month - 1, day)
        }
        if (next.before(today)) {
            next.add(java.util.Calendar.YEAR, 1)
        }
        val diffDays = ((next.timeInMillis - today.timeInMillis) / (24L * 60L * 60L * 1000L)).toInt()
        if (diffDays in 0..14) {
            alerts.add(
                CelebrationAlert(
                    employee = emp,
                    type = type,
                    daysAway = diffDays,
                    displayDate = "$day ${monthNames[month - 1]}"
                )
            )
        }
    }

    activeList.forEach { emp ->
        if (emp.dateOfBirth.isNotBlank()) checkDate(emp.dateOfBirth, emp, "Birthday")
        if (emp.dateOfJoining.isNotBlank()) checkDate(emp.dateOfJoining, emp, "Anniversary")
    }
    return alerts.sortedBy { it.daysAway }.take(6)
}

private fun buildLastSixMonthKeys(anchorMonthKey: String): List<String> {
    val parts = anchorMonthKey.split("-")
    val cal = java.util.Calendar.getInstance()
    if (parts.size == 2) {
        val y = parts[0].toIntOrNull()
        val m = parts[1].toIntOrNull()
        if (y != null && m != null && m in 1..12) {
            cal.clear()
            cal.set(y, m - 1, 1)
        }
    }
    cal.add(java.util.Calendar.MONTH, -5)
    return List(6) {
        val y = cal.get(java.util.Calendar.YEAR)
        val m = cal.get(java.util.Calendar.MONTH) + 1
        val key = String.format(java.util.Locale.US, "%04d-%02d", y, m)
        cal.add(java.util.Calendar.MONTH, 1)
        key
    }
}

