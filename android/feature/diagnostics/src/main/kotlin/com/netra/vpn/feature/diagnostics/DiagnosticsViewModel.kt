package com.netra.vpn.feature.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.netra.vpn.core.ui.UiState
import com.netra.vpn.domain.BackendHealth
import com.netra.vpn.domain.DiagnosticsRepository
import com.netra.vpn.vpn.api.VpnConnectionStatus
import com.netra.vpn.vpn.api.VpnEvent
import com.netra.vpn.vpn.core.VpnCoordinator
import com.netra.vpn.vpn.core.VpnEventLog
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    private val diagnosticsRepository: DiagnosticsRepository,
    coordinator: VpnCoordinator,
    private val eventLog: VpnEventLog,
) : ViewModel() {

    val status: StateFlow<VpnConnectionStatus> = coordinator.status
    val events: StateFlow<List<VpnEvent>> = eventLog.events

    private val _health = MutableStateFlow<UiState<BackendHealth>>(UiState.Loading)
    val health: StateFlow<UiState<BackendHealth>> = _health.asStateFlow()

    init {
        checkBackend()
    }

    fun checkBackend() {
        viewModelScope.launch {
            _health.value = UiState.Loading
            diagnosticsRepository.health().fold(
                onSuccess = { _health.value = UiState.Success(it) },
                onFailure = { _health.value = UiState.Error(it.message ?: "Backend unreachable") },
            )
        }
    }

    fun clearEvents() {
        eventLog.clear()
    }
}
