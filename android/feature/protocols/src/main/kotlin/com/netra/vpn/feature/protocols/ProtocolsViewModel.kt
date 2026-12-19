package com.netra.vpn.feature.protocols

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.netra.vpn.core.datastore.UserPreferencesRepository
import com.netra.vpn.domain.Ikev2Config
import com.netra.vpn.domain.VpnConfigRepository
import com.netra.vpn.vpn.api.VpnProtocolInfo
import com.netra.vpn.vpn.core.VpnProtocolRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ProtocolsMessage {
    SAVED,
    INVALID_INPUT,
    CLEARED,
}

@HiltViewModel
class ProtocolsViewModel @Inject constructor(
    registry: VpnProtocolRegistry,
    private val preferencesRepository: UserPreferencesRepository,
    private val configRepository: VpnConfigRepository,
) : ViewModel() {

    val protocols: List<VpnProtocolInfo> = registry.protocols

    private val initialConfig = configRepository.getIkev2Config()

    private val _selectedProtocolId = MutableStateFlow<String?>(null)
    val selectedProtocolId: StateFlow<String?> = _selectedProtocolId.asStateFlow()

    private val _savedConfig = MutableStateFlow(initialConfig)
    val savedConfig: StateFlow<Ikev2Config?> = _savedConfig.asStateFlow()

    private val _host = MutableStateFlow(initialConfig?.serverHost.orEmpty())
    val host: StateFlow<String> = _host.asStateFlow()

    private val _username = MutableStateFlow(initialConfig?.username.orEmpty())
    val username: StateFlow<String> = _username.asStateFlow()

    private val _password = MutableStateFlow(initialConfig?.password.orEmpty())
    val password: StateFlow<String> = _password.asStateFlow()

    private val _message = MutableStateFlow<ProtocolsMessage?>(null)
    val message: StateFlow<ProtocolsMessage?> = _message.asStateFlow()

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                _selectedProtocolId.value = prefs.selectedProtocolId
            }
        }
    }

    fun setHost(value: String) {
        _host.value = value
        _message.value = null
    }

    fun setUsername(value: String) {
        _username.value = value
        _message.value = null
    }

    fun setPassword(value: String) {
        _password.value = value
        _message.value = null
    }

    fun selectProtocol(info: VpnProtocolInfo) {
        if (!info.isSelectable) return
        viewModelScope.launch {
            preferencesRepository.setSelectedProtocol(info.id.wireValue)
        }
    }

    fun saveIkev2Config() {
        val host = _host.value.trim()
        val username = _username.value.trim()
        val password = _password.value
        if (host.isEmpty() || host.contains(" ") || username.isEmpty() || password.isEmpty()) {
            _message.value = ProtocolsMessage.INVALID_INPUT
            return
        }
        configRepository.saveIkev2Config(Ikev2Config(host, username, password))
        _savedConfig.value = configRepository.getIkev2Config()
        _host.value = host
        _username.value = username
        _message.value = ProtocolsMessage.SAVED
    }

    fun clearIkev2Config() {
        configRepository.clearIkev2Config()
        _savedConfig.value = null
        _host.value = ""
        _username.value = ""
        _password.value = ""
        _message.value = ProtocolsMessage.CLEARED
    }
}
