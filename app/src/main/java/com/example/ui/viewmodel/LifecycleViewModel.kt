package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.LifecycleRepository
import com.example.data.model.AdvanceEntry
import com.example.data.model.ClientRaBill
import com.example.data.model.ComplianceRecord
import com.example.data.model.Employee
import com.example.data.model.ExitSettlement
import com.example.data.model.PayrollFormatters
import com.example.data.model.SiteIncident
import com.example.data.model.WorkerTransfer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface LifecycleUiEvent {
    data class Message(val text: String) : LifecycleUiEvent
    data class Error(val text: String) : LifecycleUiEvent
}

class LifecycleViewModel(
    private val repository: LifecycleRepository,
    val currentUserId: String
) : ViewModel() {

    private val _events = MutableSharedFlow<LifecycleUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<LifecycleUiEvent> = _events.asSharedFlow()

    val transfers: StateFlow<List<WorkerTransfer>> = repository.observeTransfers(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val exitSettlements: StateFlow<List<ExitSettlement>> = repository.observeExitSettlements(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val raBills: StateFlow<List<ClientRaBill>> = repository.observeRaBills(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val complianceRecords: StateFlow<List<ComplianceRecord>> = repository.observeComplianceRecords(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val siteIncidents: StateFlow<List<SiteIncident>> = repository.observeSiteIncidents(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun transferEmployee(
        employee: Employee,
        toFirmId: String,
        toFirmName: String,
        toSite: String,
        transferDate: String,
        reason: String,
        note: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.transferEmployeeAtomic(
                userId = currentUserId,
                employee = employee,
                toFirmId = toFirmId,
                toFirmName = toFirmName,
                toSite = toSite,
                transferDate = transferDate,
                reason = reason,
                note = note
            )
            res.onSuccess {
                _events.tryEmit(LifecycleUiEvent.Message("${employee.fullName} transferred to $toSite"))
                onDone()
            }.onFailure {
                _events.tryEmit(LifecycleUiEvent.Error(it.message ?: "Transfer failed"))
            }
        }
    }

    fun togglePortalExit(
        employeeId: String,
        isEpfo: Boolean,
        marked: Boolean,
        dateIso: String = PayrollFormatters.todayIso()
    ) {
        viewModelScope.launch {
            val res = repository.togglePortalExitStatus(currentUserId, employeeId, isEpfo, marked, dateIso)
            res.onSuccess {
                val label = if (isEpfo) "EPFO" else "ESIC"
                _events.tryEmit(
                    LifecycleUiEvent.Message(
                        if (marked) "$label exit marked done" else "$label exit reopened"
                    )
                )
            }.onFailure {
                _events.tryEmit(LifecycleUiEvent.Error(it.message ?: "Could not update exit status"))
            }
        }
    }

    fun saveExitSettlement(
        settlement: ExitSettlement,
        markEmployeeInactive: Boolean,
        logAdvanceRecovery: Boolean,
        markPpeSettledIds: List<String>,
        onDone: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.saveExitSettlementAtomic(
                userId = currentUserId,
                settlement = settlement,
                markEmployeeInactive = markEmployeeInactive,
                logAdvanceRecovery = logAdvanceRecovery,
                markPpeSettledIds = markPpeSettledIds
            )
            res.onSuccess { id ->
                _events.tryEmit(LifecycleUiEvent.Message("F&F settlement saved for ${settlement.employeeName}"))
                onDone(id)
            }.onFailure {
                _events.tryEmit(LifecycleUiEvent.Error(it.message ?: "Could not save F&F settlement"))
            }
        }
    }

    fun deleteExitSettlement(settlementId: String) {
        viewModelScope.launch {
            repository.deleteExitSettlement(currentUserId, settlementId)
                .onSuccess { _events.tryEmit(LifecycleUiEvent.Message("F&F record deleted")) }
                .onFailure { _events.tryEmit(LifecycleUiEvent.Error(it.message ?: "Delete failed")) }
        }
    }

    fun saveRaBill(bill: ClientRaBill, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveRaBill(currentUserId, bill)
                .onSuccess {
                    _events.tryEmit(LifecycleUiEvent.Message("RA bill ${bill.billNumber.ifBlank { "draft" }} saved"))
                    onDone()
                }
                .onFailure { _events.tryEmit(LifecycleUiEvent.Error(it.message ?: "Could not save RA bill")) }
        }
    }

    fun deleteRaBill(billId: String) {
        viewModelScope.launch {
            repository.deleteRaBill(currentUserId, billId)
                .onSuccess { _events.tryEmit(LifecycleUiEvent.Message("RA bill deleted")) }
                .onFailure { _events.tryEmit(LifecycleUiEvent.Error(it.message ?: "Delete failed")) }
        }
    }

    fun saveComplianceRecord(record: ComplianceRecord, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveComplianceRecord(currentUserId, record)
                .onSuccess {
                    _events.tryEmit(LifecycleUiEvent.Message("Saved ${record.title}"))
                    onDone()
                }
                .onFailure { _events.tryEmit(LifecycleUiEvent.Error(it.message ?: "Could not save record")) }
        }
    }

    fun deleteComplianceRecord(recordId: String) {
        viewModelScope.launch {
            repository.deleteComplianceRecord(currentUserId, recordId)
                .onSuccess { _events.tryEmit(LifecycleUiEvent.Message("Compliance record deleted")) }
                .onFailure { _events.tryEmit(LifecycleUiEvent.Error(it.message ?: "Delete failed")) }
        }
    }

    fun saveSiteIncident(incident: SiteIncident, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveSiteIncident(currentUserId, incident)
                .onSuccess {
                    _events.tryEmit(LifecycleUiEvent.Message("Incident report saved"))
                    onDone()
                }
                .onFailure { _events.tryEmit(LifecycleUiEvent.Error(it.message ?: "Could not save incident")) }
        }
    }

    fun deleteSiteIncident(incidentId: String) {
        viewModelScope.launch {
            repository.deleteSiteIncident(currentUserId, incidentId)
                .onSuccess { _events.tryEmit(LifecycleUiEvent.Message("Incident removed")) }
                .onFailure { _events.tryEmit(LifecycleUiEvent.Error(it.message ?: "Delete failed")) }
        }
    }

    fun saveBulkAdvances(entries: List<AdvanceEntry>, onDone: (Int) -> Unit = {}) {
        viewModelScope.launch {
            repository.saveBulkAdvances(currentUserId, entries)
                .onSuccess { count ->
                    _events.tryEmit(LifecycleUiEvent.Message("Saved $count bulk advance entries"))
                    onDone(count)
                }
                .onFailure { _events.tryEmit(LifecycleUiEvent.Error(it.message ?: "Bulk advance save failed")) }
        }
    }
}
