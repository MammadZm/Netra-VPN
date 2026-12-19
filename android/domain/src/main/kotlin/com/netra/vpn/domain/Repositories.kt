package com.netra.vpn.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface ServerRepository {
    fun observeServers(): Flow<List<Server>>
    suspend fun refreshServers(): Result<Unit>
}

interface AuthRepository {
    val authenticated: StateFlow<Boolean>
    suspend fun login(email: String, password: String): Result<User>
    suspend fun register(email: String, password: String, displayName: String?): Result<User>
    suspend fun logout(): Result<Unit>
}

interface AccountRepository {
    suspend fun getProfile(): Result<User>
    suspend fun getSubscriptions(): Result<List<Subscription>>
    suspend fun getDevices(): Result<List<Device>>
    suspend fun registerDevice(): Result<Device>
}

interface DiagnosticsRepository {
    suspend fun health(): Result<BackendHealth>
}

/**
 * Local source of truth for the IKEv2/IPsec profile the user configured.
 * Secrets are persisted only through the encrypted secure storage.
 */
interface VpnConfigRepository {
    fun getIkev2Config(): Ikev2Config?
    fun saveIkev2Config(config: Ikev2Config)
    fun clearIkev2Config()
}
