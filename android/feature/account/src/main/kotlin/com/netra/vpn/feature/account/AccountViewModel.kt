package com.netra.vpn.feature.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.netra.vpn.domain.AccountRepository
import com.netra.vpn.domain.AuthRepository
import com.netra.vpn.domain.Device
import com.netra.vpn.domain.Subscription
import com.netra.vpn.domain.User
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@HiltViewModel
class AccountViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val accountRepository: AccountRepository,
) : ViewModel() {

    val authenticated: StateFlow<Boolean> = authRepository.authenticated

    private val _email = MutableStateFlow("")
    val email: StateFlow<String> = _email.asStateFlow()

    private val _password = MutableStateFlow("")
    val password: StateFlow<String> = _password.asStateFlow()

    private val _displayName = MutableStateFlow("")
    val displayName: StateFlow<String> = _displayName.asStateFlow()

    private val _registerMode = MutableStateFlow(false)
    val registerMode: StateFlow<Boolean> = _registerMode.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _profile = MutableStateFlow<User?>(null)
    val profile: StateFlow<User?> = _profile.asStateFlow()

    private val _subscriptions = MutableStateFlow<List<Subscription>>(emptyList())
    val subscriptions: StateFlow<List<Subscription>> = _subscriptions.asStateFlow()

    private val _devices = MutableStateFlow<List<Device>>(emptyList())
    val devices: StateFlow<List<Device>> = _devices.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.authenticated.collectLatest { isAuthenticated ->
                if (isAuthenticated) {
                    _profile.value = null
                    loadAccountData()
                } else {
                    _profile.value = null
                    _subscriptions.value = emptyList()
                    _devices.value = emptyList()
                }
            }
        }
    }

    fun setEmail(value: String) {
        _email.value = value
        _message.value = null
    }

    fun setPassword(value: String) {
        _password.value = value
        _message.value = null
    }

    fun setDisplayName(value: String) {
        _displayName.value = value
        _message.value = null
    }

    fun toggleMode() {
        _registerMode.value = !_registerMode.value
        _message.value = null
    }

    fun login() = submit(register = false)

    fun register() = submit(register = true)

    private fun submit(register: Boolean) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            _message.value = null
            try {
                val email = _email.value.trim()
                val password = _password.value
                if (email.isEmpty() || password.isEmpty()) {
                    _message.value = "Enter email and password"
                    return@launch
                }
                val result = if (register) {
                    authRepository.register(email, password, _displayName.value)
                } else {
                    authRepository.login(email, password)
                }
                result.onSuccess { user ->
                    _profile.value = user
                    _password.value = ""
                }.onFailure { failure ->
                    _message.value = failure.message ?: "Authentication failed"
                }
            } finally {
                _busy.value = false
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            _busy.value = true
            try {
                authRepository.logout()
                _password.value = ""
                _message.value = null
            } finally {
                _busy.value = false
            }
        }
    }

    fun refreshAccount() {
        viewModelScope.launch {
            _message.value = null
            loadAccountData()
        }
    }

    fun registerDevice() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            _message.value = null
            try {
                accountRepository.registerDevice().onSuccess { device ->
                    _devices.value = _devices.value.filterNot { it.id == device.id } + device
                }.onFailure { failure ->
                    _message.value = failure.message ?: "Unable to register device"
                }
            } finally {
                _busy.value = false
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    private suspend fun loadAccountData() {
        _busy.value = true
        try {
            accountRepository.getProfile().onSuccess { _profile.value = it }
                .onFailure { _message.value = it.message ?: "Unable to load profile" }
            accountRepository.getSubscriptions().onSuccess { _subscriptions.value = it }
                .onFailure { _message.value = it.message ?: "Unable to load subscriptions" }
            accountRepository.getDevices().onSuccess { _devices.value = it }
                .onFailure { _message.value = it.message ?: "Unable to load devices" }
        } finally {
            _busy.value = false
        }
    }
}
