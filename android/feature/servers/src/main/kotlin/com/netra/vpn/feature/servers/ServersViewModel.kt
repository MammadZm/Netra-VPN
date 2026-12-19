package com.netra.vpn.feature.servers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.netra.vpn.core.datastore.UserPreferencesRepository
import com.netra.vpn.domain.Server
import com.netra.vpn.domain.ServerRepository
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
class ServersViewModel @Inject constructor(
    private val serverRepository: ServerRepository,
    private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val _servers = MutableStateFlow<List<Server>>(emptyList())
    private val _loading = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)
    private val _message = MutableStateFlow<String?>(null)
    private val _query = MutableStateFlow("")
    private val _region = MutableStateFlow<String?>(null)
    private val _selectedServerId = MutableStateFlow<String?>(null)

    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    val error: StateFlow<String?> = _error.asStateFlow()
    val message: StateFlow<String?> = _message.asStateFlow()
    val query: StateFlow<String> = _query.asStateFlow()
    val region: StateFlow<String?> = _region.asStateFlow()
    val selectedServerId: StateFlow<String?> = _selectedServerId.asStateFlow()

    val regions: StateFlow<List<String>> = _servers
        .map { list -> list.map { it.country }.distinct().sorted() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredServers: StateFlow<List<Server>> = combine(
        _servers,
        _query,
        _region,
    ) { servers, query, region ->
        val needle = query.trim()
        servers.filter { server ->
            val matchesRegion = region == null || server.country == region
            val matchesQuery = needle.isEmpty() ||
                server.name.contains(needle, ignoreCase = true) ||
                server.city.contains(needle, ignoreCase = true) ||
                server.country.contains(needle, ignoreCase = true)
            matchesRegion && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                _selectedServerId.value = prefs.selectedServerId
            }
        }
        viewModelScope.launch {
            serverRepository.observeServers().collect { cached ->
                _servers.value = cached
            }
        }
        refresh()
    }

    fun refresh() {
        if (_loading.value) return
        viewModelScope.launch {
            _loading.value = true
            _error.value = null
            serverRepository.refreshServers().onFailure { failure ->
                if (_servers.value.isEmpty()) {
                    _error.value = failure.message ?: "Unable to load servers"
                } else {
                    _message.value = failure.message ?: "Unable to refresh servers"
                }
            }
            _loading.value = false
        }
    }

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setRegion(value: String?) {
        _region.value = value
    }

    fun clearMessage() {
        _message.value = null
    }

    fun selectServer(server: Server) {
        if (!server.isAvailable) return
        viewModelScope.launch {
            preferencesRepository.setSelectedServer(server.id)
        }
    }
}
