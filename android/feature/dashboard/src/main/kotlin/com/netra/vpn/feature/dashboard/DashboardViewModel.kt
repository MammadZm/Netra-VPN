package com.netra.vpn.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.netra.vpn.core.datastore.UserPreferences
import com.netra.vpn.core.datastore.UserPreferencesRepository
import com.netra.vpn.domain.AuthRepository
import com.netra.vpn.domain.Server
import com.netra.vpn.domain.ServerRepository
import com.netra.vpn.domain.VpnConfigRepository
import com.netra.vpn.vpn.api.VpnConnectionStatus
import com.netra.vpn.vpn.api.VpnProtocolId
import com.netra.vpn.vpn.core.VpnCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val coordinator: VpnCoordinator,
    serverRepository: ServerRepository,
    preferencesRepository: UserPreferencesRepository,
    private val vpnConfigRepository: VpnConfigRepository,
    authRepository: AuthRepository,
) : ViewModel() {

    val status: StateFlow<VpnConnectionStatus> = coordinator.status
    val authenticated: StateFlow<Boolean> = authRepository.authenticated

    private val preferences = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    val selectedServer: StateFlow<Server?> = combine(
        serverRepository.observeServers(),
        preferences,
    ) { servers, prefs ->
        servers.firstOrNull { it.id == prefs.selectedServerId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val selectedProtocolId: StateFlow<String?> = preferences
        .map { it.selectedProtocolId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _hasIkev2Config = MutableStateFlow(vpnConfigRepository.getIkev2Config() != null)
    val hasIkev2Config: StateFlow<Boolean> = _hasIkev2Config.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    fun connect() {
        viewModelScope.launch {
            val protocolId = VpnProtocolId.fromWire(selectedProtocolId.value.orEmpty())
            if (protocolId == null) {
                _actionMessage.value = "Select a VPN protocol first"
                return@launch
            }
            val server = selectedServer.value
            val result = coordinator.connect(protocolId, server?.name, server?.host)
            _actionMessage.value = result.message
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            val result = coordinator.disconnect()
            _actionMessage.value = result.message
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun refreshConfigState() {
        _hasIkev2Config.value = vpnConfigRepository.getIkev2Config() != null
    }
}
